package io.quarkiverse.dapr.reactive.messaging.it;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import io.smallrye.common.vertx.VertxContext;

@QuarkusTest
@QuarkusTestResource(value = FakeDaprSidecar.class, restrictToAnnotatedClass = true)
class DaprIncomingTest {

    private static final String SUCCESS = "SUCCESS";
    private static final String RETRY = "RETRY";

    @Inject
    OrderConsumer orderConsumer;

    @Inject
    SlowOrderConsumer slowOrderConsumer;

    @Test
    void shouldAdvertiseIncomingChannelsToTheSidecar() {
        given()
                .when().get("/dapr/subscribe")
                .then()
                .statusCode(200)
                .body("find { it.pubsubName == 'pubsub' && it.topic == 'orders' }.route", is("/pubsub/orders"))
                .body("find { it.pubsubName == 'pubsub' && it.topic == 'slow-orders' }.route", is("/pubsub/slow-orders"));
    }

    @Test
    void shouldAnswerSuccessWhenTheMessageIsAcked() {
        deliver("/pubsub/orders", "order-1")
                .then()
                .statusCode(200)
                .body("status", is(SUCCESS));

        assertThat(orderConsumer.received())
                .anySatisfy(received -> assertThat(received.payload()).isEqualTo("order-1"));
    }

    @Test
    void shouldAskDaprToRetryWhenTheMessageIsNacked() {
        deliver("/pubsub/orders", "fail")
                .then()
                .statusCode(200)
                .body("status", is(RETRY));
    }

    @Test
    void shouldDispatchTheMessageOnItsDuplicatedContext() {
        deliver("/pubsub/orders", "order-with-context")
                .then()
                .statusCode(200);

        OrderConsumer.Received received = orderConsumer.received().stream()
                .filter(r -> r.payload().equals("order-with-context"))
                .findFirst()
                .orElseThrow();
        assertThat(received.messageContext()).isNotNull();
        assertThat(VertxContext.isDuplicatedContext(received.messageContext())).isTrue();
        assertThat(received.dispatchContext()).isSameAs(received.messageContext());
    }

    @Test
    void shouldAskDaprToRetryWhenThereIsNoDemand() throws Exception {
        // The first message is held by the consumer, so the channel has no outstanding demand.
        CompletableFuture<Response> first = CompletableFuture.supplyAsync(() -> deliver("/pubsub/slow-orders", "first"));
        await().atMost(Duration.ofSeconds(10)).until(() -> slowOrderConsumer.received().contains("first"));

        deliver("/pubsub/slow-orders", "second")
                .then()
                .statusCode(200)
                .body("status", is(RETRY));
        assertThat(slowOrderConsumer.received()).doesNotContain("second");

        // Once released, the first message is acked and its delivery completes.
        slowOrderConsumer.release();
        first.get(10, TimeUnit.SECONDS)
                .then()
                .statusCode(200)
                .body("status", is(SUCCESS));
    }

    private static Response deliver(String path, String body) {
        return given()
                .contentType("application/cloudevents+json")
                .body(body)
                .when()
                .post(path);
    }
}
