package io.quarkiverse.dapr.reactive.messaging.it;

import java.util.concurrent.atomic.AtomicInteger;

import jakarta.enterprise.context.ApplicationScoped;

import io.quarkus.vertx.web.RouteFilter;
import io.vertx.ext.web.RoutingContext;

/**
 * Tracks the HTTP deliveries made by the sidecar to the {@code concurrent-orders} channel, including the ones
 * answered with {@code RETRY}.
 */
@ApplicationScoped
public class DeliveryTracker {

    private static final String PATH = "/pubsub/concurrent-orders";

    private final AtomicInteger inFlight = new AtomicInteger();
    private final AtomicInteger maxInFlight = new AtomicInteger();
    private final AtomicInteger deliveries = new AtomicInteger();

    @RouteFilter
    void track(RoutingContext context) {
        if (PATH.equals(context.normalizedPath())) {
            deliveries.incrementAndGet();
            maxInFlight.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
            context.addEndHandler(ignored -> inFlight.decrementAndGet());
        }
        context.next();
    }

    public int inFlight() {
        return inFlight.get();
    }

    public int maxInFlight() {
        return maxInFlight.get();
    }

    public int deliveries() {
        return deliveries.get();
    }

    public void reset() {
        maxInFlight.set(0);
        deliveries.set(0);
    }
}
