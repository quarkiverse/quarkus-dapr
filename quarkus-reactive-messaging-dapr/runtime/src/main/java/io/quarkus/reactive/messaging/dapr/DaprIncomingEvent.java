package io.quarkus.reactive.messaging.dapr;

import java.net.URI;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import io.smallrye.reactive.messaging.ce.DefaultCloudEventMetadataBuilder;
import io.smallrye.reactive.messaging.ce.impl.DefaultIncomingCloudEventMetadata;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpHeaders;
import io.vertx.core.json.Json;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

/**
 * Payload and metadata of an event delivered by the sidecar.
 * <p>
 * The sidecar wraps the events in a CloudEvent (structured mode): the payload is its {@code data} (or the decoded
 * {@code data_base64}) and its attributes are exposed as {@link io.smallrye.reactive.messaging.ce.IncomingCloudEventMetadata}.
 * Bodies that are not CloudEvents, e.g. with raw payload subscriptions, are passed as they are.
 */
final class DaprIncomingEvent {

    private static final Set<String> ATTRIBUTES = Set.of("specversion", "id", "source", "type", "datacontenttype",
            "dataschema", "subject", "time", "data", "data_base64");

    private final Buffer payload;
    private final List<Object> metadata;

    private DaprIncomingEvent(Buffer payload, List<Object> metadata) {
        this.payload = payload;
        this.metadata = metadata;
    }

    static DaprIncomingEvent from(RoutingContext event) {
        Buffer body = event.body().buffer();
        JsonObject cloudEvent = asCloudEvent(body);
        if (cloudEvent == null) {
            String contentType = event.request().getHeader(HttpHeaders.CONTENT_TYPE);
            Buffer payload = body == null ? Buffer.buffer() : body;
            return new DaprIncomingEvent(payload, List.of(new DaprPayloadMetadata(isJson(contentType))));
        }

        Buffer data;
        boolean json;
        if (cloudEvent.containsKey("data_base64")) {
            data = Buffer.buffer(Base64.getDecoder().decode(cloudEvent.getString("data_base64")));
            json = isJson(cloudEvent.getString("datacontenttype"));
        } else {
            // The data attribute is a JSON value: kept as JSON so it can be read as any type
            Object value = cloudEvent.getValue("data");
            data = value == null ? Buffer.buffer() : Json.encodeToBuffer(value);
            json = value != null;
        }

        List<Object> metadata = new ArrayList<>();
        metadata.add(new DaprPayloadMetadata(json));
        metadata.add(cloudEventMetadata(cloudEvent));
        return new DaprIncomingEvent(data, metadata);
    }

    Buffer payload() {
        return payload;
    }

    List<Object> metadata() {
        return metadata;
    }

    private static JsonObject asCloudEvent(Buffer body) {
        if (body == null || body.length() == 0 || body.getByte(0) != '{') {
            return null;
        }
        try {
            JsonObject json = body.toJsonObject();
            return json.containsKey("specversion") ? json : null;
        } catch (RuntimeException notJson) {
            return null;
        }
    }

    private static DefaultIncomingCloudEventMetadata<Object> cloudEventMetadata(JsonObject cloudEvent) {
        DefaultCloudEventMetadataBuilder<Object> builder = new DefaultCloudEventMetadataBuilder<>()
                .withSpecVersion(cloudEvent.getString("specversion"))
                .withId(cloudEvent.getString("id"))
                .withType(cloudEvent.getString("type"))
                .withDataContentType(cloudEvent.getString("datacontenttype"))
                .withSubject(cloudEvent.getString("subject"));
        String source = cloudEvent.getString("source");
        if (source != null) {
            builder.withSource(URI.create(source));
        }
        String dataSchema = cloudEvent.getString("dataschema");
        if (dataSchema != null) {
            builder.withDataSchema(URI.create(dataSchema));
        }
        String time = cloudEvent.getString("time");
        if (time != null) {
            builder.withTimestamp(ZonedDateTime.parse(time));
        }
        // Dapr adds its own attributes (pubsubname, topic, traceparent...) as extensions
        cloudEvent.forEach(attribute -> {
            if (!ATTRIBUTES.contains(attribute.getKey()) && attribute.getValue() != null) {
                builder.withExtension(attribute.getKey(), attribute.getValue());
            }
        });
        return new DefaultIncomingCloudEventMetadata<>(builder.build());
    }

    private static boolean isJson(String contentType) {
        return contentType != null && contentType.contains("json");
    }
}
