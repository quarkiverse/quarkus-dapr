package io.quarkiverse.dapr.reactive.messaging.it;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;

import io.vertx.core.buffer.Buffer;

/**
 * Holds every message until {@link #release()} is called, so the channel has no outstanding demand meanwhile.
 */
@ApplicationScoped
public class SlowOrderConsumer {

    private final List<String> received = new CopyOnWriteArrayList<>();
    private volatile CompletableFuture<Void> release = new CompletableFuture<>();

    @Incoming("slow-orders")
    public CompletionStage<Void> consume(Message<Buffer> message) {
        received.add(message.getPayload().toString());
        return release.thenCompose(ignored -> message.ack());
    }

    public List<String> received() {
        return received;
    }

    public void release() {
        CompletableFuture<Void> current = release;
        release = new CompletableFuture<>();
        current.complete(null);
    }
}
