package io.quarkiverse.dapr.runtime;

import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import jakarta.interceptor.Interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.dapr.actors.runtime.ActorRuntime;
import io.dapr.client.DaprClient;
import io.dapr.client.DaprClientBuilder;
import io.dapr.config.Properties;
import io.dapr.workflows.client.DaprWorkflowClient;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Tracer;
import io.quarkiverse.dapr.config.DaprConfig;
import io.quarkiverse.dapr.config.DaprRuntimeConfig;
import io.quarkiverse.dapr.core.DaprRuntime;
import io.quarkiverse.dapr.core.SyncDaprClient;
import io.quarkiverse.dapr.serializer.JacksonDaprObjectSerializer;
import io.quarkus.arc.Arc;
import io.quarkus.arc.DefaultBean;
import io.quarkus.arc.InstanceHandle;
import io.quarkus.arc.Unremovable;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.Startup;
import io.quarkus.runtime.StartupEvent;

/**
 * DaprProducer
 *
 * @author naah69
 * @date 22022-04-01 17:42:02
 */
@ApplicationScoped
public class DaprProducer {

    /**
     * Dapr SDK properties built from {@link DaprRuntimeConfig}, shared by every Dapr client created by the extension.
     */
    @Produces
    @DefaultBean
    @Singleton
    @Unremovable
    public Properties daprProperties(DaprRuntimeConfig config) {
        return new Properties(DaprRuntimeConfig.toPropertyOverrides(config));
    }

    @Produces
    @DefaultBean
    @Startup
    @Singleton
    @Unremovable
    public DaprWorkflowClient getDaprWorkflowClient(Properties properties) {
        return new DaprWorkflowClient(properties, workflowTracer());
    }

    /**
     * The Quarkus-managed OpenTelemetry {@link Tracer}, so the SDK's Durable Task client
     * creates its CLIENT span inside the caller's trace and carries the parent trace
     * context into the workflow invocation. Returns {@code null} when the application
     * does not use quarkus-opentelemetry, keeping the SDK default (no client spans).
     */
    private Tracer workflowTracer() {
        InstanceHandle<OpenTelemetry> otelHandle = Arc.container().instance(OpenTelemetry.class);
        return otelHandle.isAvailable() ? otelHandle.get().getTracer("io.quarkiverse.dapr") : null;
    }

    /**
     * Closes the client, and its gRPC channel, when the application stops, including on live reload.
     */
    void closeDaprWorkflowClient(@Disposes DaprWorkflowClient client) {
        try {
            client.close();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Produces
    @DefaultBean
    @Startup
    @Singleton
    @Unremovable
    public JacksonDaprObjectSerializer jacksonDaprObjectSerializer(ObjectMapper objectMapper) {
        return new JacksonDaprObjectSerializer(objectMapper);
    }

    @Produces
    @DefaultBean
    @Startup
    @Singleton
    @Unremovable
    public DaprClient daprClient(JacksonDaprObjectSerializer serializer, DaprRuntimeConfig config) {
        return new DaprClientBuilder()
                .withObjectSerializer(serializer)
                .withStateSerializer(serializer)
                .withPropertyOverrides(DaprRuntimeConfig.toPropertyOverrides(config))
                .build();
    }

    @Produces
    @DefaultBean
    @Startup
    @Singleton
    @Unremovable
    public SyncDaprClient syncDaprClient(DaprClient client, DaprConfig config) {
        return new SyncDaprClient(client, config);
    }

    /**
     * Creates the {@link ActorRuntime} singleton with the configured properties before any application
     * code calls {@link ActorRuntime#getInstance()}, which would otherwise create it with the SDK defaults.
     */
    void initActorRuntime(@Observes @Priority(Interceptor.Priority.PLATFORM_BEFORE) StartupEvent ev,
            Properties properties) {
        ActorRuntime.getInstance(properties);
    }

    void clearSubscribedTopics(@Observes ShutdownEvent ev) {
        DaprRuntime.getInstance().clearSubscribedTopics();
    }

    void onStop(@Observes ShutdownEvent ev, DaprClient client) {
        try {
            client.close();

        } catch (Throwable e) {

        }
    }
}
