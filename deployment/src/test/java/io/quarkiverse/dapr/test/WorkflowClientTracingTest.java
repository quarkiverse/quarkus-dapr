package io.quarkiverse.dapr.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.TimeUnit;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.dapr.workflows.WorkflowActivity;
import io.dapr.workflows.WorkflowActivityContext;
import io.dapr.workflows.client.DaprWorkflowClient;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ClientProxy;
import io.quarkus.arc.InstanceHandle;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * The Dapr workflow client was built without an OpenTelemetry {@code Tracer}, so
 * {@code DurableTaskGrpcClient} created no client span and
 * {@code DaprWorkflowClient.scheduleNewWorkflow} carried no trace context: the scheduled
 * workflow was not linked to the caller's {@code quarkus-opentelemetry} span. With the
 * Quarkus-managed {@code OpenTelemetry} bean wired into the client, the scheduling call must
 * create a {@code CLIENT} span that belongs to the caller's trace and names it as parent.
 */
public class WorkflowClientTracingTest {

    private static final String WORKFLOW_NAME = "tracePropagationWorkflow";
    private static final AttributeKey<String> TASK_NAME = AttributeKey.stringKey("durabletask.task.name");

    @ApplicationScoped
    static class InMemorySpanExporterProducer {

        @Produces
        @Singleton
        InMemorySpanExporter inMemorySpanExporter() {
            return InMemorySpanExporter.create();
        }
    }

    @Singleton
    static class ClientInjectingActivity implements WorkflowActivity {

        @Inject
        DaprWorkflowClient client;

        @Override
        public Object run(WorkflowActivityContext ctx) {
            return client != null ? "ok" : "missing";
        }
    }

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(InMemorySpanExporterProducer.class, ClientInjectingActivity.class))
            .overrideConfigKey("quarkus.dapr.devservices.enabled", "false")
            .overrideConfigKey("quarkus.dapr.workflow.enabled", "true")
            // Closed port, so scheduling fails fast; the SDK creates its client span
            // before the gRPC call, which is exactly what this test asserts on.
            .overrideConfigKey("quarkus.dapr.grpc-port", "50199");

    @Test
    void workflowSchedulingCarriesTheCurrentTraceContext() throws Exception {
        InstanceHandle<OpenTelemetry> otelHandle = Arc.container().instance(OpenTelemetry.class);
        assertThat(otelHandle.isAvailable()).as("quarkus-opentelemetry must be deployed").isTrue();

        InMemorySpanExporter exporter = Arc.container().instance(InMemorySpanExporter.class).get();

        InstanceHandle<DaprWorkflowClient> clientHandle = Arc.container().instance(DaprWorkflowClient.class);
        assertThat(clientHandle.isAvailable()).isTrue();
        DaprWorkflowClient client = clientHandle.get();
        if (client instanceof ClientProxy) {
            client = (DaprWorkflowClient) ((ClientProxy) client).arc_contextualInstance();
        }

        Tracer tracer = otelHandle.get().getTracer("io.quarkiverse.dapr.test");
        Span parent = tracer.spanBuilder("trigger-workflow").setSpanKind(SpanKind.INTERNAL).startSpan();
        try (Scope scope = parent.makeCurrent()) {
            try {
                client.scheduleNewWorkflow(WORKFLOW_NAME);
            } catch (Throwable expectedNoSidecar) {
                // no Dapr sidecar in this environment; the client span is created (and
                // ended) by the SDK around the failed gRPC call
            }
        } finally {
            parent.end();
        }

        // the SDK exports through the batch processor, so poll briefly for the export
        SpanData parentSpan = null;
        SpanData clientSpan = null;
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(10);
        while (System.currentTimeMillis() < deadline && (parentSpan == null || clientSpan == null)) {
            List<SpanData> spans = exporter.getFinishedSpanItems();
            if (parentSpan == null) {
                parentSpan = spans.stream()
                        .filter(span -> "trigger-workflow".equals(span.getName()))
                        .findFirst()
                        .orElse(null);
            }
            if (clientSpan == null) {
                clientSpan = spans.stream()
                        .filter(span -> WORKFLOW_NAME.equals(span.getAttributes().get(TASK_NAME)))
                        .findFirst()
                        .orElse(null);
            }
            Thread.sleep(100);
        }

        assertThat(parentSpan)
                .as("sanity: the caller's span must be exported by the CDI in-memory exporter")
                .isNotNull();
        assertThat(clientSpan).as("workflow client span").isNotNull();
        assertThat(clientSpan.getKind()).isEqualTo(SpanKind.CLIENT);
        assertThat(clientSpan.getTraceId())
                .as("client span must belong to the caller's trace")
                .isEqualTo(parent.getSpanContext().getTraceId());
        assertThat(clientSpan.getParentSpanId())
                .as("client span must name the caller's span as parent")
                .isEqualTo(parent.getSpanContext().getSpanId());
    }

    @Test
    void singletonActivityCanInjectWorkflowClient() {
        InstanceHandle<ClientInjectingActivity> activityHandle = Arc.container().instance(ClientInjectingActivity.class);
        assertThat(activityHandle.isAvailable()).isTrue();
        assertThat(activityHandle.get().client).isNotNull();
    }
}
