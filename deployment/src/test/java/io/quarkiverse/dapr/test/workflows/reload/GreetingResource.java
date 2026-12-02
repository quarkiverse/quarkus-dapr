package io.quarkiverse.dapr.test.workflows.reload;

import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;

import io.dapr.workflows.client.DaprWorkflowClient;
import io.dapr.workflows.client.WorkflowFailureDetails;
import io.dapr.workflows.client.WorkflowRuntimeStatus;
import io.dapr.workflows.client.WorkflowState;
import io.smallrye.common.annotation.Blocking;

@Path("/greeting")
public class GreetingResource {

    @Inject
    DaprWorkflowClient client;

    @POST
    @Blocking
    public String greet() throws InterruptedException {
        String id = client.scheduleNewWorkflow(GreetingWorkflow.class);
        for (int i = 0; i < 30; i++) {
            WorkflowState status = client.getWorkflowState(id, true);
            if (status.isCompleted()) {
                if (status.getRuntimeStatus() == WorkflowRuntimeStatus.FAILED) {
                    WorkflowFailureDetails failure = status.getFailureDetails();
                    return failure.getErrorType() + ": " + failure.getErrorMessage();
                }
                return status.getSerializedOutput();
            }
            Thread.sleep(1000);
        }
        return "timed out";
    }
}
