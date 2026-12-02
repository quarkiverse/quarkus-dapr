package io.quarkiverse.dapr.reactive.messaging.deployment;

import static io.quarkus.arc.processor.DotNames.OBJECT;
import static io.quarkus.arc.processor.DotNames.STRING;
import static java.util.Arrays.asList;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.streams.operators.ProcessorBuilder;
import org.eclipse.microprofile.reactive.streams.operators.PublisherBuilder;
import org.eclipse.microprofile.reactive.streams.operators.SubscriberBuilder;
import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.ParameterizedType;
import org.jboss.jandex.Type;
import org.reactivestreams.Processor;
import org.reactivestreams.Publisher;
import org.reactivestreams.Subscriber;

import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.deployment.IsDevelopment;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.reactive.messaging.dapr.DaprConfig;
import io.quarkus.reactive.messaging.dapr.DaprConnector;
import io.quarkus.reactive.messaging.dapr.DaprIncomingRoutes;
import io.quarkus.reactive.messaging.dapr.DaprPayloadConverter;
import io.quarkus.reactive.messaging.dapr.ReactiveDaprHandlerBean;
import io.quarkus.reactive.messaging.dapr.config.ConfigReader;
import io.quarkus.vertx.http.deployment.devmode.NotFoundPageDisplayableEndpointBuildItem;
import io.smallrye.mutiny.Multi;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

public class ReactiveMessagingDaprProcessor {

    private static final String FEATURE = "quarkus-reactive-messaging-dapr";

    private static final DotName JSON_ARRAY = DotName.createSimple(JsonArray.class.getName());
    private static final DotName JSON_OBJECT = DotName.createSimple(JsonObject.class.getName());
    private static final DotName MESSAGE = DotName.createSimple(Message.class.getName());
    private static final DotName MULTI = DotName.createSimple(Multi.class.getName());
    private static final DotName PROCESSOR = DotName.createSimple(Processor.class.getName());
    private static final DotName PROCESSOR_BUILDER = DotName.createSimple(ProcessorBuilder.class.getName());
    private static final DotName PUBLISHER = DotName.createSimple(Publisher.class.getName());
    private static final DotName PUBLISHER_BUILDER = DotName.createSimple(PublisherBuilder.class.getName());
    private static final DotName SUBSCRIBER = DotName.createSimple(Subscriber.class.getName());
    private static final DotName SUBSCRIBER_BUILDER = DotName.createSimple(SubscriberBuilder.class.getName());

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    void addBeans(BuildProducer<AdditionalBeanBuildItem> additionalBeans) {
        additionalBeans.produce(
                new AdditionalBeanBuildItem(DaprConnector.class, ReactiveDaprHandlerBean.class, ConfigReader.class,
                        DaprIncomingRoutes.class));
        // Looked up programmatically by SmallRye Reactive Messaging
        additionalBeans.produce(AdditionalBeanBuildItem.unremovableOf(DaprPayloadConverter.class));
    }

    /**
     * Lists the channel routes on the dev mode not found page. The routes are created from the runtime configuration,
     * but in dev mode the application is rebuilt when its configuration changes, so the build time values match.
     */
    @BuildStep(onlyIf = IsDevelopment.class)
    void produceNotFoundPages(BuildProducer<NotFoundPageDisplayableEndpointBuildItem> pages) {
        ConfigReader.findIncomingHttpConfigs().stream()
                .map(DaprConfig::path)
                .distinct()
                .forEach(path -> pages.produce(new NotFoundPageDisplayableEndpointBuildItem(path, "Dapr PubSub Subscription")));
    }

    @BuildStep
    void registerMessagePayloadClassesForReflection(BeanArchiveIndexBuildItem index,
            BuildProducer<ReflectiveClassBuildItem> reflectiveClasses) {

        Set<String> payloadClasses = new HashSet<>();
        for (AnnotationInstance incoming : index.getIndex()
                .getAnnotations(DotName.createSimple(Incoming.class.getName()))) {
            MethodInfo methodInfo = incoming.target().asMethod();
            List<Type> parameters = methodInfo.parameterTypes();

            if (parameters.size() == 1) {
                Type type = parameters.get(0);
                // payload can be consumed as Publisher[Builder]<PayloadObject> or Publisher[Builder]<Message<PayloadObject>>
                // or Multi<PayloadObject>, Multi<Message<PayloadObject>>
                DotName typeName = type.name();
                if (type.kind() == Type.Kind.PARAMETERIZED_TYPE && (typeName.equals(PUBLISHER_BUILDER) || typeName.equals(
                        PUBLISHER) || typeName.equals(MULTI))) {
                    List<Type> arguments = type.asParameterizedType().arguments();
                    if (!arguments.isEmpty()) {
                        collectPayloadType(payloadClasses, arguments.get(0));
                    }
                } else {
                    collectPayloadType(payloadClasses, type);
                }
            } else if (parameters.isEmpty()) {
                // @Incoming method can also return a Subscriber[Builder] or Processor[Builder] for message payloads:
                Type returnType = methodInfo.returnType();
                if ((returnType.name().equals(SUBSCRIBER_BUILDER) || returnType.name().equals(PROCESSOR_BUILDER)
                        || returnType.name().equals(SUBSCRIBER) || returnType.name().equals(PROCESSOR))
                        && returnType.kind() == Type.Kind.PARAMETERIZED_TYPE) {
                    ParameterizedType parameterizedType = returnType.asParameterizedType();
                    List<Type> arguments = parameterizedType.arguments();
                    if (!arguments.isEmpty()) {
                        collectPayloadType(payloadClasses, arguments.get(0));
                    }
                }
            }
        }

        asList(JSON_OBJECT.toString(), OBJECT.toString(), JSON_ARRAY.toString(), STRING.toString()).forEach(
                payloadClasses::remove);

        reflectiveClasses.produce(ReflectiveClassBuildItem.builder(payloadClasses.toArray(new String[] {}))
                .methods(true)
                .fields(false)
                .build());
    }

    private void collectPayloadType(Set<String> payloadClasses, Type type) {
        if (type.kind() != Type.Kind.CLASS && type.kind() != Type.Kind.PARAMETERIZED_TYPE) {
            return;
        }
        if (type.name().equals(MESSAGE)) {
            // wrapped in a message
            if (type.kind() == Type.Kind.PARAMETERIZED_TYPE) {
                Type payloadType = type.asParameterizedType().arguments().get(0);
                if (payloadType.kind() == Type.Kind.CLASS) {
                    payloadClasses.add(payloadType.name().toString());
                }
            }
        } else {
            // or used directly
            payloadClasses.add(type.name().toString());
        }
    }
}
