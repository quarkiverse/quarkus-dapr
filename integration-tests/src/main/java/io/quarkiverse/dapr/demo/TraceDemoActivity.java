package io.quarkiverse.dapr.demo;

import java.util.Locale;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import io.dapr.workflows.WorkflowActivity;
import io.dapr.workflows.WorkflowActivityContext;
import io.dapr.workflows.client.DaprWorkflowClient;

@Singleton
public class TraceDemoActivity implements WorkflowActivity {

    @Inject
    DaprWorkflowClient daprWorkflowClient;

    @Override
    public Object run(WorkflowActivityContext ctx) {
        if (daprWorkflowClient == null) {
            throw new IllegalStateException("DaprWorkflowClient was not injected");
        }
        String input = ctx.getInput(String.class);
        return input.toUpperCase(Locale.ROOT);
    }
}
