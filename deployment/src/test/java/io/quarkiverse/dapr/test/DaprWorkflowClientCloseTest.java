package io.quarkiverse.dapr.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.dapr.workflows.client.DaprWorkflowClient;
import io.grpc.ManagedChannel;
import io.quarkus.arc.Arc;
import io.quarkus.arc.ClientProxy;
import io.quarkus.arc.InstanceHandle;
import io.quarkus.test.QuarkusExtensionTest;

public class DaprWorkflowClientCloseTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class))
            .overrideConfigKey("quarkus.dapr.devservices.enabled", "false");

    @Test
    void shouldCloseTheClientWhenItIsDestroyed() throws Exception {
        InstanceHandle<DaprWorkflowClient> handle = Arc.container().instance(DaprWorkflowClient.class);
        DaprWorkflowClient client = handle.get();
        if (client instanceof ClientProxy) {
            client = (DaprWorkflowClient) ((ClientProxy) client).arc_contextualInstance();
        }
        ManagedChannel channel = grpcChannel(client);
        assertThat(channel.isShutdown()).isFalse();

        // The container destroys the client when the application stops, including on live reload
        handle.destroy();

        assertThat(channel.isShutdown()).isTrue();
    }

    /**
     * The Dapr SDK does not expose the gRPC channel of the client.
     */
    private static ManagedChannel grpcChannel(DaprWorkflowClient client) throws ReflectiveOperationException {
        Field field = DaprWorkflowClient.class.getDeclaredField("grpcChannel");
        field.setAccessible(true);
        return (ManagedChannel) field.get(client);
    }
}
