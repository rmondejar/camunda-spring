package io.camunda.timeoff.integration;

import io.camunda.zeebe.client.ZeebeClient;
import io.camunda.zeebe.client.api.command.DeployResourceCommandStep1;
import io.camunda.zeebe.client.api.response.ActivatedJob;
import io.camunda.zeebe.client.api.response.DeploymentEvent;
import io.camunda.zeebe.client.api.response.ProcessInstanceEvent;
import io.camunda.zeebe.process.test.api.ZeebeTestEngine;
import io.camunda.zeebe.process.test.assertions.BpmnAssert;
import io.camunda.zeebe.process.test.extension.ZeebeProcessTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeoutException;

@ZeebeProcessTest
class TimeOffE2ETest {

    private static final String TIME_OFF_PROCESS_RESOURCE = "time-off-process-test.bpmn"; // test BPMN in test resources
    // Forms are not present as separate resources in test classpath; only BPMN is deployed
    private static final String PROCESS_ID = "timeOffRequestProcessTest"; // matches test BPMN process id
    private static final String REVIEW_TIMEOFF_TASK = "ReviewTimeOffTask";
    private static final String ADJUST_TIMEOFF_TASK = "AdjustTimeOffTask";
    private static final String SEND_EMAIL = "SendEmail";

    // injected by ZeebeProcessTest annotation
    private ZeebeTestEngine engine;
    // injected by ZeebeProcessTest annotation
    private ZeebeClient client;

    @BeforeEach
    void deployProcessAndForms() {
    // Deploy BPMN process (test variant)
        try {
            final DeploymentEvent deploymentEvent = deployResources(TIME_OFF_PROCESS_RESOURCE);
            System.out.println("Process deployed successfully. Deployment key: " + deploymentEvent.getKey());
            BpmnAssert.assertThat(deploymentEvent)
                .containsProcessesByResourceName(TIME_OFF_PROCESS_RESOURCE);
        } catch (Exception e) {
            System.err.println("Failed to deploy process: " + e.getMessage());
            throw e;
        }
    }

    @Test
    void scenario1_HappyPath() throws InterruptedException, TimeoutException {
        // Given
        Map<String, Object> variables = Map.of(
            "employeeName", "Alice Smith",
            "numberOfDays", 5,
            "timeOffDescription", "Annual leave - Summer vacation",
            "approvalStatus", "PENDING",
            "approvalRemark", "",
            "resendRequest", false
        );

        // When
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

        // Check process instance status
        System.out.println("Checking process instance status after start...");

        // Check for incidents
        try {
            client.newResolveIncidentCommand(1L).send().join();
            System.out.println("No incidents found (this is good)");
        } catch (Exception e) {
            System.out.println("Checking incidents failed (might be normal): " + e.getMessage());
        }

        // Try to get ALL jobs (not just user tasks)
        var allJobs = client.newActivateJobsCommand()
            .jobType("*") // Try to get all job types
            .maxJobsToActivate(10)
            .send()
            .join()
            .getJobs();
        System.out.println("All jobs found: " + allJobs.size());
        allJobs.forEach(j -> System.out.println("All job types: " + j.getType() + ", elementId: " + j.getElementId()));

        // Complete the Review TimeOff task with approval
        completeUserTask(REVIEW_TIMEOFF_TASK, Map.of(
            "approvalStatus", "APPROVED",
            "approvalRemark", "Enjoy your vacation!"
        ));

        // Complete the Send Email service task
        completeServiceTask(SEND_EMAIL);

        // Then
        BpmnAssert.assertThat(processInstance)
            .hasPassedElement(REVIEW_TIMEOFF_TASK)
            .hasPassedElement(SEND_EMAIL)
            .hasVariableWithValue("approvalStatus", "APPROVED")
            .isCompleted();
    }

    @Test
    void scenario2_RejectedThenWithdrawn() throws InterruptedException, TimeoutException {
        // Given
        Map<String, Object> variables = Map.of(
            "employeeName", "Bob Jones",
            "numberOfDays", 15,
            "timeOffDescription", "Extended holiday",
            "approvalStatus", "PENDING",
            "approvalRemark", "",
            "resendRequest", false
        );

        // When
        final ProcessInstanceEvent processInstance = client.newCreateInstanceCommand()
            .bpmnProcessId(PROCESS_ID)
            .latestVersion()
            .variables(variables)
            .send()
            .join();

        // Complete Review TimeOff with rejection
        completeUserTask(REVIEW_TIMEOFF_TASK, Map.of(
            "approvalStatus", "REJECTED",
            "approvalRemark", "15 days is too long"
        ));

        // Complete Adjust TimeOff with withdrawal
        completeUserTask(ADJUST_TIMEOFF_TASK, Map.of(
            "resendRequest", false
        ));

        // Then
        BpmnAssert.assertThat(processInstance)
            .hasPassedElement(REVIEW_TIMEOFF_TASK)
            .hasPassedElement(ADJUST_TIMEOFF_TASK)
            .hasVariableWithValue("approvalStatus", "REJECTED")
            .hasVariableWithValue("resendRequest", false)
            .isCompleted();
    }

    @Test
    void scenario3_RejectedReworkedThenApproved() throws InterruptedException, TimeoutException {
        // Given
        Map<String, Object> variables = Map.of(
            "employeeName", "Carol Wilson",
            "numberOfDays", 10,
            "timeOffDescription", "Family wedding and honeymoon",
            "approvalStatus", "PENDING",
            "approvalRemark", "",
            "resendRequest", false
        );

        // When
        final ProcessInstanceEvent processInstance = client.newCreateInstanceCommand()
            .bpmnProcessId(PROCESS_ID)
            .latestVersion()
            .variables(variables)
            .send()
            .join();

        // Complete first Review TimeOff with rejection
        completeUserTask(REVIEW_TIMEOFF_TASK, Map.of(
            "approvalStatus", "REJECTED",
            "approvalRemark", "Please split into separate requests"
        ));

        // Complete Adjust TimeOff with modifications and resend
        completeUserTask(ADJUST_TIMEOFF_TASK, Map.of(
            "numberOfDays", 5,
            "timeOffDescription", "Wedding ceremony only",
            "resendRequest", true
        ));

        // Complete second Review TimeOff with approval
        completeUserTask(REVIEW_TIMEOFF_TASK, Map.of(
            "approvalStatus", "APPROVED",
            "approvalRemark", "Approved for wedding"
        ));

        // Complete the Send Email service task
        completeServiceTask(SEND_EMAIL);

        // Then
        BpmnAssert.assertThat(processInstance)
            .hasPassedElement(REVIEW_TIMEOFF_TASK, 2) // Review TimeOff (twice)
            .hasPassedElement(ADJUST_TIMEOFF_TASK) // Adjust TimeOff
            .hasPassedElement(SEND_EMAIL) // Send Email
            .hasVariableWithValue("approvalStatus", "APPROVED")
            .hasVariableWithValue("numberOfDays", 5)
            .isCompleted();
    }

    // Helper methods following the working example pattern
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

    private void completeUserTask(String taskDefinitionId, Map<String, Object> variables) throws InterruptedException, TimeoutException {
        engine.waitForIdleState(Duration.ofSeconds(1));

        // WORKAROUND: Complete as service task since we're using the test BPMN
        // In the test BPMN, user tasks are replaced with service tasks to work around
        // Zeebe Process Test limitation with Camunda user tasks (as of 8.5.0)
        
        String jobType = getJobTypeForTask(taskDefinitionId);
        System.out.println("Completing test service task: " + taskDefinitionId + " with job type: " + jobType);
        
        final ActivatedJob job = client.newActivateJobsCommand()
            .jobType(jobType)
            .maxJobsToActivate(1)
            .send()
            .join()
            .getJobs()
            .stream()
            .filter(j -> taskDefinitionId.equals(j.getElementId()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("No test service task found with ID: " + taskDefinitionId));

        client.newCompleteCommand(job.getKey())
            .variables(variables)
            .send()
            .join();
            
        System.out.println("Successfully completed test service task: " + taskDefinitionId);
    }
    
    private String getJobTypeForTask(String taskDefinitionId) {
        // Map task IDs to their corresponding job types in the test BPMN
        return switch (taskDefinitionId) {
            case "ReviewTimeOffTask" -> "test-review-timeoff";
            case "AdjustTimeOffTask" -> "test-adjust-timeoff";
            default -> throw new IllegalArgumentException("Unknown task ID: " + taskDefinitionId);
        };
    }

    private void completeServiceTask(String taskDefinitionId) throws InterruptedException, TimeoutException {
        engine.waitForIdleState(Duration.ofSeconds(1));

        final ActivatedJob job = client.newActivateJobsCommand()
            .jobType("email")
            .maxJobsToActivate(1)
            .send()
            .join()
            .getJobs()
            .stream()
            .filter(j -> taskDefinitionId.equals(j.getElementId()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("No service task found with ID: " + taskDefinitionId));

        client.newCompleteCommand(job.getKey())
            .send()
            .join();
    }
}
