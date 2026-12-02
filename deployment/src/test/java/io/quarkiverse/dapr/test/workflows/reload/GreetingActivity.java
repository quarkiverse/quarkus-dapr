package io.quarkiverse.dapr.test.workflows.reload;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;

import io.dapr.workflows.WorkflowActivity;
import io.dapr.workflows.WorkflowActivityContext;

@ApplicationScoped
public class GreetingActivity implements WorkflowActivity {

    @Inject
    Greeter greeter;

    @Override
    @ActivateRequestContext
    public Object run(WorkflowActivityContext ctx) {
        return greeter.greet();
    }
}
