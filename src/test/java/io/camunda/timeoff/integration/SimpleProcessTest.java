package io.camunda.timeoff.integration;

import io.camunda.zeebe.client.ZeebeClient;
import io.camunda.zeebe.client.api.command.DeployResourceCommandStep1;
import io.camunda.zeebe.client.api.response.DeploymentEvent;
import io.camunda.zeebe.client.api.response.ProcessInstanceEvent;
import io.camunda.zeebe.process.test.api.ZeebeTestEngine;
import io.camunda.zeebe.process.test.assertions.BpmnAssert;
import io.camunda.zeebe.process.test.extension.ZeebeProcessTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

@ZeebeProcessTest
class SimpleProcessTest {

    private static final String TIME_OFF_PROCESS_RESOURCE = "time-off-process.bpmn";
    private static final String PROCESS_ID = "timeOffRequestProcess";

    // injected by ZeebeProcessTest annotation
    private ZeebeTestEngine engine;
    // injected by ZeebeProcessTest annotation
    private ZeebeClient client;

    @BeforeEach
    void deployProcess() {
        // Deploy forms first
        try {
            final DeploymentEvent formsDeployment = deployResources("adjust-time-off.form", "review-time-off.form");
            System.out.println("Forms deployed successfully. Key: " + formsDeployment.getKey());
        } catch (Exception e) {
            System.err.println("Failed to deploy forms: " + e.getMessage());
            e.printStackTrace();
        }

        // Deploy BPMN process
        final DeploymentEvent deploymentEvent = deployResources(TIME_OFF_PROCESS_RESOURCE);
        System.out.println("Process deployed successfully. Key: " + deploymentEvent.getKey());
        
        BpmnAssert.assertThat(deploymentEvent)
            .containsProcessesByResourceName(TIME_OFF_PROCESS_RESOURCE);
    }

    @Test
    void testProcessCanStart() throws InterruptedException, java.util.concurrent.TimeoutException {
        // Given
        Map<String, Object> variables = Map.of(
            "employeeName", "Test User",
            "numberOfDays", 1,
            "timeOffDescription", "Test request",
            "approvalStatus", "PENDING",
            "approvalRemark", "",
            "resendRequest", false
        );

        // When
        System.out.println("Starting process instance...");
        final ProcessInstanceEvent processInstance = client.newCreateInstanceCommand()
            .bpmnProcessId(PROCESS_ID)
            .latestVersion()
            .variables(variables)
            .send()
            .join();

        System.out.println("Process instance created with ID: " + processInstance.getProcessInstanceKey());
        System.out.println("Process definition key: " + processInstance.getProcessDefinitionKey());

        // Wait for the engine to process
        engine.waitForIdleState(Duration.ofSeconds(5));
        System.out.println("Engine idle, checking jobs...");

        // Check what jobs are available
        var allUserTasks = client.newActivateJobsCommand()
            .jobType("io.camunda.zeebe:userTask")
            .maxJobsToActivate(10)
            .send()
            .join()
            .getJobs();

        System.out.println("User task jobs found: " + allUserTasks.size());
        allUserTasks.forEach(j -> System.out.println("User task job: " + j.getElementId() + ", Type: " + j.getType()));

        // Check all job types
        var allJobs = client.newActivateJobsCommand()
            .jobType("*")
            .maxJobsToActivate(10)
            .send()
            .join()
            .getJobs();

        System.out.println("All jobs found: " + allJobs.size());
        allJobs.forEach(j -> System.out.println("Job: " + j.getElementId() + ", Type: " + j.getType()));

        // Then - check the process status more thoroughly
        System.out.println("Checking process status...");
        
        // Try to see if the process completed
        BpmnAssert.assertThat(processInstance).isStarted();
        
        // Let's see if the process is waiting or completed
        try {
            BpmnAssert.assertThat(processInstance).isCompleted();
            System.out.println("Process is COMPLETED - this might be the issue!");
        } catch (AssertionError e) {
            System.out.println("Process is NOT completed (waiting) - this is expected: " + e.getMessage());
        }

        // Check if it's waiting at the user task
        try {
            BpmnAssert.assertThat(processInstance).isWaitingAtElements("ReviewTimeOffTask");
            System.out.println("Process is waiting at ReviewTimeOffTask");
            
            // Try a different approach - complete the user task using ZeebeTestEngine
            System.out.println("Trying to complete user task using test engine...");
            
            // Complete user task directly using variables
            var completionVars = Map.of(
                "approvalStatus", "APPROVED",
                "approvalRemark", "Test approval"
            );
            
            // Let me try using the client to complete by process instance
            System.out.println("Process instance key: " + processInstance.getProcessInstanceKey());
            
            // Try to use modify command or publish message
            // This is just a test to see what methods are available
            System.out.println("Available methods for completion exploration...");
            
        } catch (Exception e) {
            System.out.println("Error completing user task: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private DeploymentEvent deployResources(final String... resources) {
        final DeployResourceCommandStep1 commandStep1 = client.newDeployResourceCommand();

        DeployResourceCommandStep1.DeployResourceCommandStep2 commandStep2 = null;
        for (final String process : resources) {
            if (commandStep2 == null) {
                commandStep2 = commandStep1.addResourceFromClasspath(process);
            } else {
                commandStep2 = commandStep2.addResourceFromClasspath(process);
            }
        }

        if (commandStep2 == null) {
            throw new IllegalArgumentException("No resources provided for deployment");
        }
        return commandStep2.send().join();
    }
}
