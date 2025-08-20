package io.camunda.timeoff.model;

import java.util.Date;

/**
 * TimeOff-aligned model for HR time off requests.
 * Mirrors the fields of TimeOffRequest to maintain compatibility with the BPMN and controllers.
 */
public class TimeOff {

  private String employeeName;
  private Integer numberOfDays;
  private String timeOffDescription;
  private String approvalStatus = "PENDING";
  private String approvalRemark;
  private Boolean resendRequest;
  // Added to support controller usage
  private String processInstanceId;
  private Date dateCreated;
  private Date lastUpdated;

  public TimeOff() {}

  public String getEmployeeName() { return employeeName; }
  public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

  public Integer getNumberOfDays() { return numberOfDays; }
  public void setNumberOfDays(Integer numberOfDays) { this.numberOfDays = numberOfDays; }

  public String getTimeOffDescription() { return timeOffDescription; }
  public void setTimeOffDescription(String timeOffDescription) { this.timeOffDescription = timeOffDescription; }

  public String getApprovalStatus() { return approvalStatus; }
  public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }

  public String getApprovalRemark() { return approvalRemark; }
  public void setApprovalRemark(String approvalRemark) { this.approvalRemark = approvalRemark; }

  public Boolean getResendRequest() { return resendRequest; }
  public void setResendRequest(Boolean resendRequest) { this.resendRequest = resendRequest; }

  public String getProcessInstanceId() { return processInstanceId; }
  public void setProcessInstanceId(String processInstanceId) { this.processInstanceId = processInstanceId; }

  public Date getDateCreated() { return dateCreated; }
  public void setDateCreated(Date dateCreated) { this.dateCreated = dateCreated; }

  public Date getLastUpdated() { return lastUpdated; }
  public void setLastUpdated(Date lastUpdated) { this.lastUpdated = lastUpdated; }
}
