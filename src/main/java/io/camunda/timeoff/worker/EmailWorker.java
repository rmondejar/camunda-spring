package io.camunda.timeoff.worker;

import io.camunda.zeebe.client.api.response.ActivatedJob;
import io.camunda.zeebe.spring.client.annotation.JobWorker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class EmailWorker {

  private final static Logger LOG = LoggerFactory.getLogger(EmailWorker.class);

  @JobWorker(type = "email")
  public void sendEmail(final ActivatedJob job) {
    var variables = job.getVariablesAsMap();
    String employeeName = (String) variables.get("employeeName");
    Integer numberOfDays = (Integer) variables.get("numberOfDays");
    String description = (String) variables.get("timeOffDescription");
    String approvalStatus = (String) variables.get("approvalStatus");
    String approvalRemark = (String) variables.get("approvalRemark");

    String message_content = String.format(
      "Time Off Request for %s:\nDays: %d\nDescription: %s\nStatus: %s\nRemark: %s",
      employeeName, numberOfDays, description, approvalStatus, approvalRemark
    );

    LOG.info("Sending email with message content: {}", message_content);
    // Add email sending logic here
  }
}
