package io.quarkiverse.dapr.reactive.messaging.it;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;

/**
 * Publishes and consumes orders through a real sidecar. Each order takes a while to be processed, so concurrent
 * deliveries from the sidecar would overlap.
 */
@ApplicationScoped
public class ConcurrentOrderConsumer {

    private static final long PROCESSING_TIME_MS = 200;

    private final List<String> received = new CopyOnWriteArrayList<>();

    @Inject
    @Channel("concurrent-orders-out")
    Emitter<String> emitter;

    @Incoming("concurrent-orders")
    public CompletionStage<Void> consume(Message<String> message) {
        received.add(message.getPayload());
        return CompletableFuture
                .runAsync(() -> {
                }, CompletableFuture.delayedExecutor(PROCESSING_TIME_MS, TimeUnit.MILLISECONDS))
                .thenCompose(ignored -> message.ack());
    }

    public Emitter<String> emitter() {
        return emitter;
    }

    public List<String> received() {
        return received;
    }
}
