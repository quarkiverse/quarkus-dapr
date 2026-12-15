package io.quarkiverse.dapr.reactive.messaging.it;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.is;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.junit.jupiter.api.Test;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.reactive.messaging.ce.IncomingCloudEventMetadata;
import io.vertx.core.json.JsonObject;

@QuarkusTest
@QuarkusTestResource(value = FakeDaprSidecar.class, restrictToAnnotatedClass = true)
class DaprPayloadTest {

    @Inject
    TypedOrderConsumer consumer;

    @Test
    void shouldConvertTheCloudEventDataToThePayloadType() {
        deliver("/pubsub/typed-orders", cloudEvent("order-1").put("data", new JsonObject()
                .put("id", "order-1")
                .put("quantity", 2)));

        Message<Order> message = consumer.orders().stream()
                .filter(m -> m.getPayload().getId().equals("order-1"))
                .findFirst()
                .orElseThrow();
        assertThat(message.getPayload().getQuantity()).isEqualTo(2);
    }

    @Test
    void shouldExposeTheCloudEventAttributesAsMetadata() {
        deliver("/pubsub/typed-orders", cloudEvent("order-2").put("data", new JsonObject().put("id", "order-2")));

        Message<Order> message = consumer.orders().stream()
                .filter(m -> m.getPayload().getId().equals("order-2"))
                .findFirst()
                .orElseThrow();
        IncomingCloudEventMetadata<?> cloudEvent = TypedOrderConsumer.cloudEvent(message);
        assertThat(cloudEvent.getId()).isEqualTo("order-2");
        assertThat(cloudEvent.getSource()).isEqualTo(URI.create("orders-service"));
        assertThat(cloudEvent.getType()).isEqualTo("com.dapr.event.sent");
        assertThat(cloudEvent.getExtension("pubsubname")).hasValue("pubsub");
    }

    @Test
    void shouldReadAJsonStringAsText() {
        deliver("/pubsub/text-orders", cloudEvent("order-3").put("data", "order-3"));

        await().atMost(Duration.ofSeconds(10)).until(() -> consumer.texts().contains("order-3"));
    }

    @Test
    void shouldDecodeBase64Data() {
        byte[] data = "binary-order".getBytes(StandardCharsets.UTF_8);
        deliver("/pubsub/binary-orders", cloudEvent("order-4")
                .put("datacontenttype", "application/octet-stream")
                .put("data_base64", Base64.getEncoder().encodeToString(data)));

        await().atMost(Duration.ofSeconds(10)).until(() -> consumer.binaries().stream()
                .anyMatch(binary -> new String(binary, StandardCharsets.UTF_8).equals("binary-order")));
    }

    @Test
    void shouldPassARawPayloadAsItIs() {
        given()
                .contentType("text/plain")
                .body("raw-order")
                .when()
                .post("/pubsub/text-orders")
                .then()
                .statusCode(200);

        await().atMost(Duration.ofSeconds(10)).until(() -> consumer.texts().contains("raw-order"));
    }

    private static JsonObject cloudEvent(String id) {
        return new JsonObject()
                .put("specversion", "1.0")
                .put("id", id)
                .put("source", "orders-service")
                .put("type", "com.dapr.event.sent")
                .put("datacontenttype", "application/json")
                .put("pubsubname", "pubsub");
    }

    private static void deliver(String path, JsonObject cloudEvent) {
        given()
                .contentType("application/cloudevents+json")
                .body(cloudEvent.encode())
                .when()
                .post(path)
                .then()
                .statusCode(200)
                .body("status", is("SUCCESS"));
    }
}
