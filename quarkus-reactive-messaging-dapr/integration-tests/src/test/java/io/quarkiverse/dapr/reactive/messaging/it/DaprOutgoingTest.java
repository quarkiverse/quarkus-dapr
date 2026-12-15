package io.quarkiverse.dapr.reactive.messaging.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.junit.jupiter.api.Test;

import io.dapr.v1.DaprPubsubProtos.PublishEventRequest;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.common.vertx.VertxContext;
import io.smallrye.reactive.messaging.providers.locals.LocalContextMetadata;
import io.vertx.core.Context;
import io.vertx.core.Vertx;

@QuarkusTest
@QuarkusTestResource(value = FakeDaprSidecar.class, restrictToAnnotatedClass = true)
class DaprOutgoingTest {

    @Inject
    OrderPublisher publisher;

    @Inject
    Vertx vertx;

    @Test
    void shouldPublishTheMessageToTheSidecar() throws Exception {
        publisher.published().send("order-1").toCompletableFuture().get(10, TimeUnit.SECONDS);

        assertThat(FakeDaprSidecar.PUBLISHED)
                .anySatisfy(request -> {
                    assertThat(request.getPubsubName()).isEqualTo("pubsub");
                    assertThat(request.getTopic()).isEqualTo("published");
                    assertThat(request.getData().toStringUtf8()).contains("order-1");
                });
    }

    @Test
    void shouldNackTheMessageWhenTheSidecarRejectsIt() {
        CompletableFuture<Void> sent = publisher.rejected().send("order-2").toCompletableFuture();

        assertThatThrownBy(() -> sent.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class);
        assertThat(FakeDaprSidecar.PUBLISHED)
                .extracting(PublishEventRequest::getTopic)
                .contains(FakeDaprSidecar.REJECTED_TOPIC);
    }

    @Test
    void shouldAckOnTheMessageContext() throws Exception {
        Context context = VertxContext.createNewDuplicatedContext(vertx.getOrCreateContext());
        CompletableFuture<Context> messageContext = new CompletableFuture<>();
        CompletableFuture<Context> ackContext = new CompletableFuture<>();

        context.runOnContext(ignored -> publisher.published().send(Message.of("order-3").withAckWithMetadata(metadata -> {
            messageContext.complete(metadata.get(LocalContextMetadata.class).map(LocalContextMetadata::context).orElse(null));
            ackContext.complete(Vertx.currentContext());
            return CompletableFuture.completedFuture(null);
        })));

        // The Dapr client resumes on a gRPC thread, the ack must still run on the context attached to the message.
        assertThat(messageContext.get(10, TimeUnit.SECONDS)).isNotNull();
        assertThat(ackContext.get(10, TimeUnit.SECONDS)).isSameAs(messageContext.get());
    }

    @Test
    void shouldKeepPublishingAfterAMessageIsAcked() throws Exception {
        publisher.published().send("order-4").toCompletableFuture().get(10, TimeUnit.SECONDS);
        publisher.published().send("order-5").toCompletableFuture().get(10, TimeUnit.SECONDS);

        assertThat(FakeDaprSidecar.PUBLISHED)
                .extracting(request -> request.getData().toStringUtf8())
                .anySatisfy(data -> assertThat(data).contains("order-4"))
                .anySatisfy(data -> assertThat(data).contains("order-5"));
    }
}
