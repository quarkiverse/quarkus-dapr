package io.quarkiverse.dapr.reactive.messaging.it;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.config.ConfigProvider;
import org.testcontainers.Testcontainers;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.utility.DockerImageName;

import io.dapr.testcontainers.Component;
import io.dapr.testcontainers.DaprContainer;
import io.dapr.testcontainers.DaprContainerConstants;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * Real Dapr sidecar started with {@code --app-max-concurrency}, backed by a Redis {@code pubsub} component.
 * <p>
 * The in-memory pub/sub calls the subscription handler sequentially, so it never delivers concurrently. The Redis
 * component does (10 concurrent handlers by default), which makes the sidecar concurrency limit observable.
 */
public class DaprSidecarContainer implements QuarkusTestResourceLifecycleManager {

    static final int APP_MAX_CONCURRENCY = 1;

    private Network network;
    private GenericContainer<?> redis;
    private DaprContainer dapr;

    @Override
    public Map<String, String> start() {
        int appPort = ConfigProvider.getConfig().getOptionalValue("quarkus.http.test-port", Integer.class).orElse(8081);
        Testcontainers.exposeHostPorts(appPort);

        network = Network.newNetwork();
        redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                .withNetwork(network)
                .withNetworkAliases("redis");
        redis.start();

        dapr = new AppMaxConcurrencyDaprContainer()
                .withAppName("reactive-messaging-dapr-it")
                .withAppPort(appPort)
                .withAppChannelAddress("host.testcontainers.internal")
                .withComponent(new Component("pubsub", "pubsub.redis", "v1",
                        Map.of("redisHost", "redis:6379", "redisPassword", "")))
                .withNetwork(network);
        dapr.start();

        return Map.of(
                "quarkus.dapr.sidecar-ip", dapr.getHost(),
                "quarkus.dapr.http-port", String.valueOf(dapr.getHttpPort()),
                "quarkus.dapr.grpc-port", String.valueOf(dapr.getGrpcPort()));
    }

    @Override
    public void stop() {
        if (dapr != null) {
            dapr.stop();
        }
        if (redis != null) {
            redis.stop();
        }
        if (network != null) {
            network.close();
        }
    }

    /**
     * {@link DaprContainer} has no option for {@code --app-max-concurrency}, so it is appended to the daprd command.
     */
    private static class AppMaxConcurrencyDaprContainer extends DaprContainer {

        AppMaxConcurrencyDaprContainer() {
            super(DaprContainerConstants.DAPR_RUNTIME_IMAGE_TAG);
        }

        @Override
        protected void configure() {
            super.configure();
            List<String> command = new ArrayList<>(List.of(getCommandParts()));
            command.add("--app-max-concurrency");
            command.add(String.valueOf(APP_MAX_CONCURRENCY));
            setCommand(command.toArray(String[]::new));
        }
    }
}
