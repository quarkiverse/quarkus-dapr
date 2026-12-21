package io.quarkus.reactive.messaging.dapr;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Type;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Message;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.smallrye.reactive.messaging.MessageConverter;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

/**
 * Converts the payload of the messages received from the sidecar to the type expected by the {@code @Incoming} method.
 */
@ApplicationScoped
public class DaprPayloadConverter implements MessageConverter {

    @Inject
    ObjectMapper objectMapper;

    @Override
    public boolean canConvert(Message<?> in, Type target) {
        return in.getPayload() instanceof Buffer
                && target != Buffer.class
                && in.getMetadata(DaprPayloadMetadata.class).isPresent();
    }

    @Override
    public Message<?> convert(Message<?> in, Type target) {
        Buffer payload = (Buffer) in.getPayload();
        boolean json = in.getMetadata(DaprPayloadMetadata.class).map(DaprPayloadMetadata::isJson).orElse(false);
        return in.withPayload(convert(payload, json, target));
    }

    private Object convert(Buffer payload, boolean json, Type target) {
        if (target == byte[].class) {
            return payload.getBytes();
        }
        if (target == String.class) {
            // A JSON string (e.g. "order") is unquoted, any other payload is returned as text
            return json && payload.length() > 0 && payload.getByte(0) == '"'
                    ? read(payload, objectMapper.constructType(String.class))
                    : payload.toString();
        }
        if (target == JsonObject.class) {
            return payload.toJsonObject();
        }
        if (target == JsonArray.class) {
            return payload.toJsonArray();
        }
        return read(payload, objectMapper.constructType(target));
    }

    private Object read(Buffer payload, JavaType type) {
        try {
            return objectMapper.readValue(payload.getBytes(), type);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to convert the Dapr message payload to " + type, e);
        }
    }
}
