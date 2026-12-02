package io.quarkiverse.dapr.reactive.messaging.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import jakarta.enterprise.context.ApplicationScoped;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusDevModeTest;

public class ReactiveMessagingDaprDevModeTest {

    private static final String CONFIG = "quarkus.dapr.devservices.enabled=false\n"
            + "mp.messaging.incoming.orders.connector=quarkus-dapr\n"
            + "mp.messaging.incoming.orders.pubsubName=pubsub\n"
            + "mp.messaging.incoming.orders.topic=orders\n";

    @RegisterExtension
    static final QuarkusDevModeTest devModeTest = new QuarkusDevModeTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClass(OrderConsumer.class)
                    .addAsResource(new StringAsset(CONFIG), "application.properties"));

    @Test
    public void shouldListTheChannelRouteOnTheNotFoundPage() {
        given()
                .accept("text/html")
                .when().get("/does-not-exist")
                .then()
                .statusCode(404)
                .body(containsString("/pubsub/orders"));
    }

    @Test
    public void shouldOnlyAdvertiseTheCurrentTopicAfterALiveReload() {
        given()
                .when().get("/dapr/subscribe")
                .then()
                .statusCode(200)
                .body("find { it.topic == 'orders' }.route", is("/pubsub/orders"));

        devModeTest.modifyResourceFile("application.properties", config -> config.replace("topic=orders", "topic=orders-v2"));

        given()
                .when().get("/dapr/subscribe")
                .then()
                .statusCode(200)
                .body("find { it.topic == 'orders-v2' }.route", is("/pubsub/orders-v2"))
                .body("find { it.topic == 'orders' }", nullValue());
    }

    @ApplicationScoped
    public static class OrderConsumer {

        @Incoming("orders")
        public void consume(String order) {
        }
    }
}
