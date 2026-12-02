package io.quarkiverse.dapr.test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.dapr.test.workflows.reload.Greeter;
import io.quarkiverse.dapr.test.workflows.reload.GreetingActivity;
import io.quarkiverse.dapr.test.workflows.reload.GreetingResource;
import io.quarkiverse.dapr.test.workflows.reload.GreetingWorkflow;
import io.quarkus.test.QuarkusDevModeTest;

public class DaprWorkflowLiveReloadTest {

    @RegisterExtension
    static final QuarkusDevModeTest devModeTest = new QuarkusDevModeTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(GreetingWorkflow.class, GreetingActivity.class, Greeter.class, GreetingResource.class)
                    .addAsResource(new StringAsset("greeting=hello\n"), "application.properties"));

    @Test
    public void shouldRunTheReloadedActivityWithAnActiveRequestContext() {
        given()
                .when().post("/greeting")
                .then()
                .statusCode(200)
                .body(is("\"hello\""));

        devModeTest.modifyResourceFile("application.properties",
                config -> config.replace("greeting=hello", "greeting=hola"));

        given()
                .when().post("/greeting")
                .then()
                .statusCode(200)
                .body(is("\"hola\""));
    }
}
