package io.quarkus.reactive.messaging.dapr;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;

import org.eclipse.microprofile.reactive.messaging.Message;

import io.smallrye.common.vertx.VertxContext;
import io.smallrye.reactive.messaging.providers.locals.LocalContextMetadata;
import io.vertx.core.Context;
import io.vertx.core.Vertx;

/**
 * Associates messages with the Vert.x (duplicated) context they were created on, so that every
 * asynchronous callback triggered for a message (ack, nack, client calls) is dispatched back on
 * that same context instead of whatever thread happens to complete the underlying future
 * (e.g. an OkHttp/gRPC I/O thread used by the Dapr client).
 */
final class DaprVertxContext {

    private DaprVertxContext() {
    }

    /**
     * Returns the current duplicated context, creating one if the caller runs on a root context.
     * Returns {@code null} when not called from a Vert.x thread.
     */
    static Context current() {
        return VertxContext.getOrCreateDuplicatedContext();
    }

    /**
     * Returns the context attached to the message (e.g. by an incoming connector) or, when absent,
     * the current duplicated context.
     */
    static Context of(Message<?> message) {
        return message.getMetadata(LocalContextMetadata.class)
                .map(LocalContextMetadata::context)
                .orElseGet(DaprVertxContext::current);
    }

    static void runOnContext(Context context, Runnable action) {
        if (context == null || Vertx.currentContext() == context) {
            action.run();
        } else {
            context.runOnContext(ignored -> action.run());
        }
    }

    static <T> CompletionStage<T> callOnContext(Context context, Supplier<CompletionStage<T>> action) {
        if (context == null || Vertx.currentContext() == context) {
            return action.get();
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        context.runOnContext(ignored -> action.get().whenComplete((result, failure) -> {
            if (failure != null) {
                future.completeExceptionally(failure);
            } else {
                future.complete(result);
            }
        }));
        return future;
    }
}
