package io.quarkus.reactive.messaging.dapr;

import java.util.concurrent.CompletionStage;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.streams.operators.ReactiveStreams;
import org.eclipse.microprofile.reactive.streams.operators.SubscriberBuilder;

import io.dapr.client.DaprClient;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Context;

public class DaprSink {

    private final DaprClient daprClient;
    private final String pubsubName;
    private final String topic;
    private final SubscriberBuilder<Message<?>, Void> subscriber;

    public DaprSink(DaprClient daprClient, String pubsubName, String topic) {
        this.daprClient = daprClient;
        this.pubsubName = pubsubName;
        this.topic = topic;
        // flatMapCompletionStage does not accept null elements, so the stage completes with the message
        // instead of Void: a null element would fail the stream and cancel the channel.
        subscriber = ReactiveStreams.<Message<?>> builder()
                .flatMapCompletionStage(message -> publish(message).thenApply(ignored -> message))
                .ignore();
    }

    private CompletionStage<Void> publish(Message<?> message) {
        // Use the context attached to the message (or the current duplicated one) so the resulting
        // ack/nack is dispatched on the message's context, regardless of the thread the Dapr client
        // (OkHttp/gRPC) resumes on. The publication itself is asynchronous and never blocks the caller.
        Context context = DaprVertxContext.of(message);
        return Uni.createFrom()
                .completionStage(() -> daprClient.publishEvent(pubsubName, topic, message.getPayload()).toFuture())
                .onItemOrFailure().transformToUni((unused, throwable) -> Uni.createFrom()
                        .completionStage(() -> DaprVertxContext.callOnContext(context,
                                () -> throwable != null ? message.nack(throwable) : message.ack())))
                .subscribeAsCompletionStage();
    }

    SubscriberBuilder<Message<?>, Void> sink() {
        return subscriber;
    }
}
