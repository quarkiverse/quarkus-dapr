package io.quarkiverse.dapr.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.Set;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.dapr.workflows.Workflow;
import io.dapr.workflows.WorkflowStub;
import io.dapr.workflows.runtime.WorkflowRuntimeBuilder;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ClientProxy;
import io.quarkus.arc.InstanceHandle;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * A workflow declared as a nested (static inner) class must be registered under its
 * canonical name, because {@code DaprWorkflowClient.scheduleNewWorkflow(Class)} looks the
 * workflow up by {@code Class#getCanonicalName()}. Registering it under the Jandex binary
 * name ({@code com.acme.Outer$Nested}) makes scheduling by class fail with
 * {@code IllegalStateException: No factory found for orchestrator: com.acme.Outer.Nested}.
 */
public class DaprWorkflowNestedClassTest {

    public static class Outer {

        @ApplicationScoped
        public static class NestedGreetingWorkflow implements Workflow {

            @Override
            public WorkflowStub create() {
                return ctx -> ctx.complete("hello");
            }
        }
    }

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Outer.class, Outer.NestedGreetingWorkflow.class))
            .overrideConfigKey("quarkus.dapr.devservices.enabled", "false");

    @Test
    void nestedWorkflowIsRegisteredUnderItsCanonicalName() throws Exception {
        InstanceHandle<WorkflowRuntimeBuilder> handle = Arc.container().instance(WorkflowRuntimeBuilder.class);
        assertThat(handle.isAvailable()).isTrue();

        WorkflowRuntimeBuilder builder = handle.get();
        if (builder instanceof ClientProxy) {
            builder = (WorkflowRuntimeBuilder) ((ClientProxy) builder).arc_contextualInstance();
        }

        Set<String> registered = registeredWorkflows(builder);

        assertThat(registered)
                .contains("io.quarkiverse.dapr.test.DaprWorkflowNestedClassTest.Outer.NestedGreetingWorkflow")
                .doesNotContain("io.quarkiverse.dapr.test.DaprWorkflowNestedClassTest$Outer$NestedGreetingWorkflow");
    }

    /**
     * The Dapr SDK does not expose the registered orchestration names.
     */
    private static Set<String> registeredWorkflows(WorkflowRuntimeBuilder builder)
            throws ReflectiveOperationException {
        Field field = WorkflowRuntimeBuilder.class.getDeclaredField("workflowSet");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Set<String> workflowSet = (Set<String>) field.get(builder);
        return workflowSet;
    }
}
