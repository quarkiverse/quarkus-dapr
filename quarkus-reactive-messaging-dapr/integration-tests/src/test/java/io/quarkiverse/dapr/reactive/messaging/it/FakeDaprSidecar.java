package io.quarkiverse.dapr.reactive.messaging.it;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.google.protobuf.Empty;

import io.dapr.v1.DaprGrpc;
import io.dapr.v1.DaprPubsubProtos.PublishEventRequest;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

/**
 * Fake Dapr sidecar exposing the gRPC pub/sub API used by the Dapr client.
 * <p>
 * Every published event is recorded, and publications to the {@value #REJECTED_TOPIC} topic are rejected.
 */
public class FakeDaprSidecar implements QuarkusTestResourceLifecycleManager {

    static final String REJECTED_TOPIC = "rejected";

    static final List<PublishEventRequest> PUBLISHED = new CopyOnWriteArrayList<>();

    private Server server;

    @Override
    public Map<String, String> start() {
        try {
            server = ServerBuilder.forPort(0)
                    .addService(new DaprGrpc.DaprImplBase() {
                        @Override
                        public void publishEvent(PublishEventRequest request, StreamObserver<Empty> responseObserver) {
                            PUBLISHED.add(request);
                            if (REJECTED_TOPIC.equals(request.getTopic())) {
                                responseObserver.onError(Status.INVALID_ARGUMENT
                                        .withDescription("topic rejected by the fake sidecar")
                                        .asRuntimeException());
                            } else {
                                responseObserver.onNext(Empty.getDefaultInstance());
                                responseObserver.onCompleted();
                            }
                        }
                    })
                    .build()
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Map.of(
                "quarkus.dapr.sidecar-ip", "127.0.0.1",
                "quarkus.dapr.grpc-port", String.valueOf(server.getPort()));
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdownNow();
        }
    }
}
