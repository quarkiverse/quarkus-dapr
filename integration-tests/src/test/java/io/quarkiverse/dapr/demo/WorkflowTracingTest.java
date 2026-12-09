package io.quarkiverse.dapr.demo;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;

import java.time.Duration;
import java.util.List;

import jakarta.inject.Inject;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
public class WorkflowTracingTest {

    private static final AttributeKey<String> HTTP_ROUTE = AttributeKey.stringKey("http.route");
    private static final AttributeKey<String> TASK_NAME = AttributeKey.stringKey("durabletask.task.name");
    private static final AttributeKey<String> INSTANCE_ID = AttributeKey.stringKey("durabletask.task.instance_id");
    private static final AttributeKey<String> ACTIVITY_NAME = AttributeKey.stringKey("durabletask.activity.name");

    @Inject
    InMemorySpanExporter spanExporter;

    @BeforeEach
    void resetExporter() {
        spanExporter.reset();
    }

    @Test
    void shouldPropagateTraceContextFromHttpEndpointToWorkflow() {
        String instanceId = given()
                .contentType("text/plain")
                .body("hello tracing")
                .when()
                .post("/dapr/workflow/trace")
                .then()
                .statusCode(202)
                .extract()
                .header("Workflow-Instance-Id");

        assertThat(instanceId).isNotBlank();

        Awaitility.await()
                .atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> given()
                        .when()
                        .get("/dapr/workflow/{workflowId}/result", instanceId)
                        .then()
                        .statusCode(200)
                        .body(is("HELLO TRACING")));

        Awaitility.await()
                .atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> {
                    List<SpanData> spans = spanExporter.getFinishedSpanItems();

                    SpanData httpSpan = spans.stream()
                            .filter(s -> s.getKind() == SpanKind.SERVER
                                    && "/dapr/workflow/trace".equals(s.getAttributes().get(HTTP_ROUTE)))
                            .findFirst()
                            .orElse(null);
                    assertThat(httpSpan)
                            .as("HTTP server span for POST /dapr/workflow/trace")
                            .isNotNull();

                    SpanData clientSpan = spans.stream()
                            .filter(s -> s.getKind() == SpanKind.CLIENT
                                    && TraceDemoWorkflow.class.getCanonicalName().equals(s.getAttributes().get(TASK_NAME))
                                    && instanceId.equals(s.getAttributes().get(INSTANCE_ID)))
                            .findFirst()
                            .orElse(null);
                    assertThat(clientSpan)
                            .as("DaprWorkflowClient span for TraceDemoWorkflow")
                            .isNotNull();
                    assertThat(clientSpan.getTraceId())
                            .as("workflow client span must belong to the HTTP request's trace")
                            .isEqualTo(httpSpan.getTraceId());
                    assertThat(clientSpan.getParentSpanId())
                            .as("workflow client span must name the HTTP request span as parent")
                            .isEqualTo(httpSpan.getSpanId());

                    SpanData activitySpan = spans.stream()
                            .filter(s -> TraceDemoActivity.class.getName().equals(s.getAttributes().get(ACTIVITY_NAME))
                                    && instanceId.equals(s.getAttributes().get(INSTANCE_ID)))
                            .findFirst()
                            .orElse(null);
                    assertThat(activitySpan)
                            .as("workflow activity span for TraceDemoActivity")
                            .isNotNull();
                    assertThat(activitySpan.getTraceId())
                            .as("workflow activity span must share the HTTP request's trace")
                            .isEqualTo(httpSpan.getTraceId());
                });
    }
}
