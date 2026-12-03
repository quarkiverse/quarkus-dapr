package io.quarkiverse.dapr.reactive.messaging.it;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;

@ApplicationScoped
public class OrderPublisher {

    @Inject
    @Channel("published")
    Emitter<String> published;

    @Inject
    @Channel("rejected")
    Emitter<String> rejected;

    public Emitter<String> published() {
        return published;
    }

    public Emitter<String> rejected() {
        return rejected;
    }
}
