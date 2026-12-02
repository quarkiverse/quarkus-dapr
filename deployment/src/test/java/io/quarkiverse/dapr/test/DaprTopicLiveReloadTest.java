package io.quarkiverse.dapr.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.dapr.Topic;
import io.dapr.client.domain.CloudEvent;
import io.quarkus.test.QuarkusDevModeTest;

public class DaprTopicLiveReloadTest {

    private static final String CONFIG = "quarkus.dapr.devservices.enabled=false\n"
            + "orders.topic=orders\n";

    @RegisterExtension
    static final QuarkusDevModeTest devModeTest = new QuarkusDevModeTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClass(OrderResource.class)
                    .addAsResource(new StringAsset(CONFIG), "application.properties"));

    @Test
    public void shouldOnlyAdvertiseTheCurrentTopicAfterALiveReload() {
        given()
                .when().get("/dapr/subscribe")
                .then()
                .statusCode(200)
                .body("find { it.topic == 'orders' }.route", is("/orders"));

        devModeTest.modifyResourceFile("application.properties",
                config -> config.replace("orders.topic=orders", "orders.topic=orders-v2"));

        given()
                .when().get("/dapr/subscribe")
                .then()
                .statusCode(200)
                .body("find { it.topic == 'orders-v2' }.route", is("/orders"))
                .body("find { it.topic == 'orders' }", nullValue());
    }

    @Path("/orders")
    public static class OrderResource {

        @POST
        @Topic(name = "${orders.topic}", pubsubName = "pubsub")
        public void consume(CloudEvent<String> event) {
        }
    }
}
