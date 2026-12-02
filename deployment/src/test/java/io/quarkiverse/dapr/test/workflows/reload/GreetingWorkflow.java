package io.quarkiverse.dapr.test.workflows.reload;

import jakarta.enterprise.context.ApplicationScoped;

import io.dapr.workflows.Workflow;
import io.dapr.workflows.WorkflowStub;

@ApplicationScoped
public class GreetingWorkflow implements Workflow {

    @Override
    public WorkflowStub create() {
        return ctx -> ctx.complete(ctx.callActivity(GreetingActivity.class.getName(), String.class).await());
    }
}
