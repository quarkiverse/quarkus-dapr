package io.quarkiverse.dapr.reactive.messaging.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import jakarta.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.dapr.client.DaprClient;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import reactor.core.publisher.Flux;

/**
 * End-to-end test through a real Dapr sidecar: the connector publishes, the sidecar discovers the incoming channel
 * from {@code /dapr/subscribe} and delivers the events to it.
 */
@QuarkusTest
@QuarkusTestResource(value = DaprSidecarContainer.class, restrictToAnnotatedClass = true)
class DaprSidecarTest {

    @Inject
    ConcurrentOrderConsumer consumer;

    @Inject
    DeliveryTracker tracker;

    @Inject
    DaprClient daprClient;

    @BeforeEach
    void waitForTheSubscription() {
        // The sidecar loads the subscriptions once the application is up; events published before are not
        // delivered to the application, so publish until one of them is.
        await().atMost(Duration.ofMinutes(1)).pollInterval(Duration.ofSeconds(1)).until(() -> {
            consumer.emitter().send("warm-up");
            return consumer.received().contains("warm-up");
        });
        // Lets the remaining warm-up deliveries complete before resetting the counters.
        await().pollDelay(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(10)).until(() -> tracker.inFlight() == 0);
        consumer.received().clear();
        tracker.reset();
    }

    @Test
    void shouldDeliverEveryOrderWithinTheSidecarConcurrencyLimit() {
        List<String> orders = IntStream.rangeClosed(1, 5).mapToObj(i -> "order-" + i).collect(Collectors.toList());
        // The connector publishes one event at a time, so the orders are published concurrently with the client
        // to get concurrent deliveries from the sidecar.
        Flux.fromIterable(orders)
                .flatMap(order -> daprClient.publishEvent("pubsub", "concurrent-orders", order))
                .blockLast(Duration.ofSeconds(30));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(orders)
                .allSatisfy(order -> assertThat(consumer.received()).contains(order)));

        // The sidecar never exceeds --app-max-concurrency, so the connector always has demand for the delivery:
        // every order is delivered exactly once, without any RETRY.
        assertThat(tracker.maxInFlight()).isEqualTo(DaprSidecarContainer.APP_MAX_CONCURRENCY);
        assertThat(tracker.deliveries()).isEqualTo(orders.size());
    }
}
