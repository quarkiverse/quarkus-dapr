package io.quarkiverse.dapr.demo;

import jakarta.enterprise.context.ApplicationScoped;

import io.dapr.workflows.Workflow;
import io.dapr.workflows.WorkflowStub;

@ApplicationScoped
public class TraceDemoWorkflow implements Workflow {

    @Override
    public WorkflowStub create() {
        return ctx -> {
            String input = ctx.getInput(String.class);
            String result = ctx.callActivity(TraceDemoActivity.class.getName(), input, String.class).await();
            ctx.complete(result);
        };
    }
}
