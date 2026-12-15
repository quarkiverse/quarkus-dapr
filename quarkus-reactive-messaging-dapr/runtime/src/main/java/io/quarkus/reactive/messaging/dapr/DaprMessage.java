package io.quarkus.reactive.messaging.dapr;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import org.eclipse.microprofile.reactive.messaging.Metadata;

import io.smallrye.reactive.messaging.providers.locals.ContextAwareMessage;
import io.smallrye.reactive.messaging.providers.locals.LocalContextMetadata;
import io.vertx.core.Context;

public class DaprMessage<T> implements ContextAwareMessage<T> {

    private final T payload;
    private final Consumer<Throwable> failureHandler;
    private final Runnable successHandler;
    private final Metadata metadata;

    DaprMessage(T payload, List<Object> metadata, Runnable successHandler, Consumer<Throwable> failureHandler) {
        this.payload = payload;
        this.successHandler = successHandler;
        this.failureHandler = failureHandler;
        // Created on the Vert.x context of the incoming HTTP request. Reusing that (duplicated) context
        // keeps request-scoped data, such as the tracing information sent by the sidecar, attached to
        // the message. ContextOperator dispatches the message downstream on this context.
        Context context = DaprVertxContext.current();
        Metadata messageMetadata = Metadata.from(metadata);
        this.metadata = context == null ? messageMetadata : messageMetadata.with(new LocalContextMetadata(context));
    }

    @Override
    public T getPayload() {
        return payload;
    }

    @Override
    public Metadata getMetadata() {
        return metadata;
    }

    @Override
    public Supplier<CompletionStage<Void>> getAck() {
        return () -> completeOnMessageContext(successHandler);
    }

    @Override
    public Function<Throwable, CompletionStage<Void>> getNack() {
        return error -> completeOnMessageContext(() -> failureHandler.accept(error));
    }

    private CompletionStage<Void> completeOnMessageContext(Runnable action) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        runOnMessageContext(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (RuntimeException any) {
                future.completeExceptionally(any);
            }
        });
        return future;
    }

}
