package io.quarkiverse.dapr.reactive.messaging.it;

import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;

import io.smallrye.reactive.messaging.ce.IncomingCloudEventMetadata;

/**
 * Consumes the payloads converted to the type declared by each {@code @Incoming} method.
 */
@ApplicationScoped
public class TypedOrderConsumer {

    private final List<Message<Order>> orders = new CopyOnWriteArrayList<>();
    private final List<String> texts = new CopyOnWriteArrayList<>();
    private final List<byte[]> binaries = new CopyOnWriteArrayList<>();

    @Incoming("typed-orders")
    public CompletionStage<Void> consume(Message<Order> message) {
        orders.add(message);
        return message.ack();
    }

    @Incoming("text-orders")
    public void consume(String text) {
        texts.add(text);
    }

    @Incoming("binary-orders")
    public void consume(byte[] binary) {
        binaries.add(binary);
    }

    public List<Message<Order>> orders() {
        return orders;
    }

    public List<String> texts() {
        return texts;
    }

    public List<byte[]> binaries() {
        return binaries;
    }

    public static IncomingCloudEventMetadata<?> cloudEvent(Message<?> message) {
        return message.getMetadata(IncomingCloudEventMetadata.class).orElseThrow();
    }
}
