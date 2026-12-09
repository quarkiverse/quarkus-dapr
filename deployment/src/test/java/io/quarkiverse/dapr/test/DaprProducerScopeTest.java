package io.quarkiverse.dapr.test;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.dapr.client.DaprClient;
import io.dapr.config.Properties;
import io.dapr.workflows.client.DaprWorkflowClient;
import io.quarkiverse.dapr.core.SyncDaprClient;
import io.quarkiverse.dapr.serializer.JacksonDaprObjectSerializer;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * The beans produced by {@code DaprProducer} were all {@code @Singleton}: a pseudo-scoped bean
 * injects the same raw instance into every injection point, which makes it impossible to mock
 * (e.g. via {@code @InjectMock}) for anything that captured the instance earlier. With the normal
 * {@code @ApplicationScoped} scope, injection points receive a {@link ClientProxy} instead of the
 * raw instance, while all of them still resolve to one shared contextual instance per bean.
 */
public class DaprProducerScopeTest {

    @ApplicationScoped
    public static class FirstInjectionPoint {

        private final DaprClient daprClient;
        private final DaprWorkflowClient daprWorkflowClient;
        private final Properties daprProperties;
        private final JacksonDaprObjectSerializer objectSerializer;
        private final SyncDaprClient syncDaprClient;

        @Inject
        FirstInjectionPoint(DaprClient daprClient, DaprWorkflowClient daprWorkflowClient,
                Properties daprProperties, JacksonDaprObjectSerializer objectSerializer,
                SyncDaprClient syncDaprClient) {
            this.daprClient = daprClient;
            this.daprWorkflowClient = daprWorkflowClient;
            this.daprProperties = daprProperties;
            this.objectSerializer = objectSerializer;
            this.syncDaprClient = syncDaprClient;
        }

        DaprClient daprClient() {
            return daprClient;
        }

        DaprWorkflowClient daprWorkflowClient() {
            return daprWorkflowClient;
        }

        Properties daprProperties() {
            return daprProperties;
        }

        JacksonDaprObjectSerializer objectSerializer() {
            return objectSerializer;
        }

        SyncDaprClient syncDaprClient() {
            return syncDaprClient;
        }
    }

    @ApplicationScoped
    public static class SecondInjectionPoint {

        private final DaprClient daprClient;
        private final DaprWorkflowClient daprWorkflowClient;
        private final Properties daprProperties;
        private final JacksonDaprObjectSerializer objectSerializer;
        private final SyncDaprClient syncDaprClient;

        @Inject
        SecondInjectionPoint(DaprClient daprClient, DaprWorkflowClient daprWorkflowClient,
                Properties daprProperties, JacksonDaprObjectSerializer objectSerializer,
                SyncDaprClient syncDaprClient) {
            this.daprClient = daprClient;
            this.daprWorkflowClient = daprWorkflowClient;
            this.daprProperties = daprProperties;
            this.objectSerializer = objectSerializer;
            this.syncDaprClient = syncDaprClient;
        }

        DaprClient daprClient() {
            return daprClient;
        }

        DaprWorkflowClient daprWorkflowClient() {
            return daprWorkflowClient;
        }

        Properties daprProperties() {
            return daprProperties;
        }

        JacksonDaprObjectSerializer objectSerializer() {
            return objectSerializer;
        }

        SyncDaprClient syncDaprClient() {
            return syncDaprClient;
        }
    }

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(FirstInjectionPoint.class, SecondInjectionPoint.class))
            .overrideConfigKey("quarkus.dapr.devservices.enabled", "false")
            // The injection-point holders below are not injected anywhere themselves,
            // so they would be dropped by Arc's unused-bean removal.
            .overrideConfigKey("quarkus.arc.remove-unused-beans", "false");

    @Test
    void injectionPointsGetClientProxiesOfTheProducedBeans() {
        FirstInjectionPoint first = Arc.container().instance(FirstInjectionPoint.class).get();
        SecondInjectionPoint second = Arc.container().instance(SecondInjectionPoint.class).get();

        assertThat(first.daprClient()).as("DaprClient").isInstanceOf(ClientProxy.class);
        assertThat(second.daprClient()).as("DaprClient").isInstanceOf(ClientProxy.class);
        assertThat(first.daprWorkflowClient()).as("DaprWorkflowClient").isInstanceOf(ClientProxy.class);
        assertThat(second.daprWorkflowClient()).as("DaprWorkflowClient").isInstanceOf(ClientProxy.class);
        assertThat(first.daprProperties()).as("Properties").isInstanceOf(ClientProxy.class);
        assertThat(second.daprProperties()).as("Properties").isInstanceOf(ClientProxy.class);
        assertThat(first.objectSerializer()).as("JacksonDaprObjectSerializer").isInstanceOf(ClientProxy.class);
        assertThat(second.objectSerializer()).as("JacksonDaprObjectSerializer").isInstanceOf(ClientProxy.class);
        assertThat(first.syncDaprClient()).as("SyncDaprClient").isInstanceOf(ClientProxy.class);
        assertThat(second.syncDaprClient()).as("SyncDaprClient").isInstanceOf(ClientProxy.class);
    }

    @Test
    void allInjectionPointsStillShareOneContextualInstancePerBean() {
        FirstInjectionPoint first = Arc.container().instance(FirstInjectionPoint.class).get();
        SecondInjectionPoint second = Arc.container().instance(SecondInjectionPoint.class).get();

        assertThat(((ClientProxy) first.daprClient()).arc_contextualInstance())
                .as("DaprClient contextual instance")
                .isSameAs(((ClientProxy) second.daprClient()).arc_contextualInstance());
        assertThat(((ClientProxy) first.daprWorkflowClient()).arc_contextualInstance())
                .as("DaprWorkflowClient contextual instance")
                .isSameAs(((ClientProxy) second.daprWorkflowClient()).arc_contextualInstance());
        assertThat(((ClientProxy) first.daprProperties()).arc_contextualInstance())
                .as("Properties contextual instance")
                .isSameAs(((ClientProxy) second.daprProperties()).arc_contextualInstance());
        assertThat(((ClientProxy) first.objectSerializer()).arc_contextualInstance())
                .as("JacksonDaprObjectSerializer contextual instance")
                .isSameAs(((ClientProxy) second.objectSerializer()).arc_contextualInstance());
        assertThat(((ClientProxy) first.syncDaprClient()).arc_contextualInstance())
                .as("SyncDaprClient contextual instance")
                .isSameAs(((ClientProxy) second.syncDaprClient()).arc_contextualInstance());
    }
}
