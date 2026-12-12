package io.quarkiverse.dapr.reactive.messaging.it;

import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;

import io.smallrye.reactive.messaging.providers.locals.LocalContextMetadata;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;

/**
 * Acks every message, except the ones whose payload is {@code fail}, which are nacked.
 */
@ApplicationScoped
public class OrderConsumer {

    private final List<Received> received = new CopyOnWriteArrayList<>();

    @Incoming("orders")
    public CompletionStage<Void> consume(Message<Buffer> message) {
        String payload = message.getPayload().toString();
        Context messageContext = message.getMetadata(LocalContextMetadata.class)
                .map(LocalContextMetadata::context)
                .orElse(null);
        received.add(new Received(payload, Vertx.currentContext(), messageContext));

        if ("fail".equals(payload)) {
            return message.nack(new IllegalArgumentException("Rejected order"));
        }
        return message.ack();
    }

    public List<Received> received() {
        return received;
    }

    /**
     * A received message, along with the context it was dispatched on and the context attached to it.
     */
    public static final class Received {

        private final String payload;
        private final Context dispatchContext;
        private final Context messageContext;

        Received(String payload, Context dispatchContext, Context messageContext) {
            this.payload = payload;
            this.dispatchContext = dispatchContext;
            this.messageContext = messageContext;
        }

        public String payload() {
            return payload;
        }

        public Context dispatchContext() {
            return dispatchContext;
        }

        public Context messageContext() {
            return messageContext;
        }
    }
}
