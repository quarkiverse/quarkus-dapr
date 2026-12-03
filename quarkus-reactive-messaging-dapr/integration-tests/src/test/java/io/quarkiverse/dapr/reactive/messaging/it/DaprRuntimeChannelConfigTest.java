package io.quarkiverse.dapr.reactive.messaging.it;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import java.util.Map;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.quarkus.test.junit.QuarkusTest;

/**
 * The topic of an incoming channel is overridden when the application starts (e.g. by an environment variable): the
 * route and the subscription must follow the runtime value, not the one used to build the application.
 */
@QuarkusTest
@QuarkusTestResource(value = DaprRuntimeChannelConfigTest.RenamedTopic.class, restrictToAnnotatedClass = true)
class DaprRuntimeChannelConfigTest {

    @Inject
    OrderConsumer orderConsumer;

    @Test
    void shouldSubscribeToTheRuntimeTopic() {
        given()
                .when().get("/dapr/subscribe")
                .then()
                .statusCode(200)
                .body("find { it.pubsubName == 'pubsub' && it.topic == 'orders-v2' }.route", is("/pubsub/orders-v2"))
                .body("find { it.pubsubName == 'pubsub' && it.topic == 'orders' }", nullValue());
    }

    @Test
    void shouldDeliverToTheRuntimeRoute() {
        given()
                .contentType("text/plain")
                .body("order-v2")
                .when()
                .post("/pubsub/orders-v2")
                .then()
                .statusCode(200)
                .body("status", is("SUCCESS"));

        assertThat(orderConsumer.received()).anySatisfy(received -> assertThat(received.payload()).isEqualTo("order-v2"));
    }

    public static class RenamedTopic implements QuarkusTestResourceLifecycleManager {

        @Override
        public Map<String, String> start() {
            return Map.of("mp.messaging.incoming.orders.topic", "orders-v2");
        }

        @Override
        public void stop() {
        }
    }
}
