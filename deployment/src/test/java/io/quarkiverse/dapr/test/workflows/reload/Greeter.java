package io.quarkiverse.dapr.test.workflows.reload;

import jakarta.enterprise.context.RequestScoped;

import org.eclipse.microprofile.config.inject.ConfigProperty;

@RequestScoped
public class Greeter {

    @ConfigProperty(name = "greeting")
    String greeting;

    public String greet() {
        return greeting;
    }
}
