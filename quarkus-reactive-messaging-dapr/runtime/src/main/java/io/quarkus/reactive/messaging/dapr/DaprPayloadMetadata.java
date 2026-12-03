package io.quarkus.reactive.messaging.dapr;

/**
 * Describes the payload of a message received from the sidecar, so {@link DaprPayloadConverter} knows how to read it.
 */
public class DaprPayloadMetadata {

    private final boolean json;

    DaprPayloadMetadata(boolean json) {
        this.json = json;
    }

    /**
     * @return whether the payload is JSON, e.g. the {@code data} attribute of a CloudEvent
     */
    public boolean isJson() {
        return json;
    }
}
