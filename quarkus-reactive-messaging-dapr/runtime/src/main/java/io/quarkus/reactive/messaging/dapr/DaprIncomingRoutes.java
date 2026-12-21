package io.quarkus.reactive.messaging.dapr;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.ConfigProvider;

import io.quarkiverse.dapr.config.DaprConfig.DaprPubSubConfig;
import io.quarkiverse.dapr.core.DaprRuntime;
import io.quarkus.reactive.messaging.dapr.config.ConfigReader;
import io.quarkus.runtime.configuration.MemorySize;
import io.vertx.core.http.HttpMethod;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;

/**
 * Exposes the incoming channels to the sidecar when the application starts.
 * <p>
 * The pub/sub and topic of a channel are runtime configuration ({@code mp.messaging.incoming.*}), so both the routes
 * and the subscriptions advertised on {@code /dapr/subscribe} are created from the values the application starts with,
 * not from the ones used to build it.
 */
@Singleton
public class DaprIncomingRoutes {

    private static final String MAX_BODY_SIZE = "quarkus.http.limits.max-body-size";

    @Inject
    ConfigReader config;

    @Inject
    ReactiveDaprHandlerBean handler;

    @Inject
    io.quarkiverse.dapr.config.DaprConfig daprConfig;

    void register(@Observes Router router) {
        Map<String, DaprConfig> configsByPath = new LinkedHashMap<>();
        config.getConfigs().forEach(channel -> configsByPath.putIfAbsent(channel.path(), channel));
        if (configsByPath.isEmpty()) {
            return;
        }

        BodyHandler bodyHandler = BodyHandler.create(false);
        ConfigProvider.getConfig().getOptionalValue(MAX_BODY_SIZE, MemorySize.class)
                .ifPresent(size -> bodyHandler.setBodyLimit(size.asLongValue()));
        ReactiveDaprHandler httpHandler = new ReactiveDaprHandler(handler);

        configsByPath.values().forEach(channel -> {
            router.route(channel.path())
                    .method(HttpMethod.POST)
                    .method(HttpMethod.PUT)
                    .handler(bodyHandler)
                    .handler(httpHandler);
            DaprRuntime.getInstance().addSubscribedTopic(channel.pubsubName(), channel.topic(), "", 0, channel.path(),
                    consumeMetadata(channel.pubsubName()));
        });
    }

    private Map<String, String> consumeMetadata(String pubsubName) {
        return Optional.ofNullable(daprConfig.pubSub())
                .map(pubSubConfigs -> pubSubConfigs.get(pubsubName))
                .map(DaprPubSubConfig::consumeMetadata)
                .<Map<String, String>> map(HashMap::new)
                .orElseGet(HashMap::new);
    }
}
