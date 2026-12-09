package io.quarkiverse.dapr.demo;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import io.dapr.workflows.client.DaprWorkflowClient;
import io.dapr.workflows.client.WorkflowRuntimeStatus;
import io.dapr.workflows.client.WorkflowState;

@Path("/dapr/workflow")
public class WorkflowTraceResource {

    @Inject
    DaprWorkflowClient daprWorkflowClient;

    @POST
    @Path("/trace")
    @Consumes(MediaType.TEXT_PLAIN)
    @Produces(MediaType.TEXT_PLAIN)
    public Response startTraceWorkflow(String input) {
        String instanceId = daprWorkflowClient.scheduleNewWorkflow(TraceDemoWorkflow.class, input);
        return Response.accepted(instanceId)
                .header("Workflow-Instance-Id", instanceId)
                .build();
    }

    @GET
    @Path("/{workflowId}/result")
    @Produces(MediaType.TEXT_PLAIN)
    public Response getWorkflowResult(@PathParam("workflowId") String workflowId) {
        WorkflowState state = daprWorkflowClient.getWorkflowState(workflowId, true);
        if (state != null && WorkflowRuntimeStatus.COMPLETED.equals(state.getRuntimeStatus())) {
            return Response.ok(state.readOutputAs(String.class)).build();
        }
        return Response.status(Response.Status.ACCEPTED).build();
    }
}
