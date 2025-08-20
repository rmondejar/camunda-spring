package io.camunda.timeoff.integration;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.camunda.timeoff.controller.TimeOffController;
import io.camunda.timeoff.model.TimeOff;
import io.camunda.timeoff.service.TaskService;
import io.camunda.timeoff.service.ZeebeService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = TimeOffController.class)
@Import(TimeOffControllerTest.MockConfig.class)
public class TimeOffControllerTest {

  @TestConfiguration
  static class MockConfig {
    @Bean ZeebeService zeebeService() { return Mockito.mock(ZeebeService.class); }
    @Bean TaskService taskService() { return Mockito.mock(TaskService.class); }
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private ZeebeService zeebeService;
  @Autowired private TaskService taskService;

  @Test
  void startTimeOffRequest_CreatesNewInstance() throws Exception {
    var mockEvt = Mockito.mock(io.camunda.zeebe.client.api.response.ProcessInstanceEvent.class);
    when(mockEvt.getProcessInstanceKey()).thenReturn(123L);
    when(mockEvt.getBpmnProcessId()).thenReturn("timeOffRequestProcess");
    when(mockEvt.getVersion()).thenReturn(1);
    when(zeebeService.startProcessByBpmnProcessId(Mockito.eq("timeOffRequestProcess"), any()))
        .thenReturn(mockEvt);

    TimeOff req = new TimeOff();
    req.setEmployeeName("Alice Smith");
    req.setNumberOfDays(5);
    req.setTimeOffDescription("Annual vacation");

    mockMvc
        .perform(
            post("/timeOff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.processInstanceKey", is(123)))
        .andExpect(jsonPath("$.bpmnProcessId", is("timeOffRequestProcess")))
        .andExpect(jsonPath("$.variables.employeeName", is("Alice Smith")))
        .andExpect(jsonPath("$.variables.numberOfDays", is(5)))
        .andExpect(jsonPath("$.variables.timeOffDescription", is("Annual vacation")))
        .andExpect(jsonPath("$.variables.approvalStatus", is("PENDING")))
        .andExpect(jsonPath("$.variables.approvalRemark", is("")))
        .andExpect(jsonPath("$.variables.resendRequest", is(false)));
  }

  @Test
  void reviewTimeOff_ApproveWithRemark() throws Exception {
    mockMvc
        .perform(
            post("/timeOff/{taskKey}/approve", 456L)
                .param("status", "APPROVED")
                .param("remark", "Approved, enjoy your vacation!"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.approvalStatus", is("APPROVED")));
  }

  @Test
  void reviewTimeOff_RejectWithRemark() throws Exception {
    mockMvc
        .perform(
            post("/timeOff/{taskKey}/approve", 456L)
                .param("status", "REJECTED")
                .param("remark", "Please reduce the number of days"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.approvalStatus", is("REJECTED")));
  }

  @Test
  void adjustTimeOff_UpdateAndResend() throws Exception {
    Map<String, Object> adjustments = Map.of(
        "numberOfDays", 3,
        "timeOffDescription", "Reduced to 3 days as requested",
        "resendRequest", true
    );

    mockMvc
        .perform(
            post("/timeOff/{taskKey}/update", 789L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adjustments)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.resendRequest", is(true)));
  }

  @Test
  void adjustTimeOff_WithdrawRequest() throws Exception {
    Map<String, Object> withdraw = Map.of(
        "resendRequest", false,
        "timeOffDescription", "Withdrawing request"
    );

    mockMvc
        .perform(
            post("/timeOff/{taskKey}/update", 789L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(withdraw)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.resendRequest", is(false)));
  }

  @Test
  void scenario1_HappyPath_DirectlyApproved() throws Exception {
    // 1. Start the request
    var mockEvt = Mockito.mock(io.camunda.zeebe.client.api.response.ProcessInstanceEvent.class);
    when(mockEvt.getProcessInstanceKey()).thenReturn(123L);
    when(mockEvt.getBpmnProcessId()).thenReturn("timeOffRequestProcess");
    when(mockEvt.getVersion()).thenReturn(1);
    when(zeebeService.startProcessByBpmnProcessId(Mockito.eq("timeOffRequestProcess"), any()))
        .thenReturn(mockEvt);

    TimeOff req = new TimeOff();
    req.setEmployeeName("Alice Smith");
    req.setNumberOfDays(5);
    req.setTimeOffDescription("Annual leave - Summer vacation");

    mockMvc
        .perform(
            post("/timeOff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.processInstanceKey", is(123)))
        .andExpect(jsonPath("$.variables.employeeName", is("Alice Smith")))
        .andExpect(jsonPath("$.variables.approvalStatus", is("PENDING")));

    // 2. Direct approval by HR
    mockMvc
        .perform(
            post("/timeOff/{taskKey}/approve", 456L)
                .param("status", "APPROVED")
                .param("remark", "Approved, dates look good. Enjoy your vacation!"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.approvalStatus", is("APPROVED")));
  }

  @Test
  void scenario2_RejectedThenWithdrawn() throws Exception {
    // 1. Start the request
    var mockEvt = Mockito.mock(io.camunda.zeebe.client.api.response.ProcessInstanceEvent.class);
    when(mockEvt.getProcessInstanceKey()).thenReturn(124L);
    when(mockEvt.getBpmnProcessId()).thenReturn("timeOffRequestProcess");
    when(mockEvt.getVersion()).thenReturn(1);
    when(zeebeService.startProcessByBpmnProcessId(Mockito.eq("timeOffRequestProcess"), any()))
        .thenReturn(mockEvt);

    TimeOff req = new TimeOff();
    req.setEmployeeName("Bob Jones");
    req.setNumberOfDays(15);
    req.setTimeOffDescription("Extended holiday");

    mockMvc
        .perform(
            post("/timeOff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.variables.approvalStatus", is("PENDING")));

    // 2. HR rejects due to length
    mockMvc
        .perform(
            post("/timeOff/{taskKey}/approve", 457L)
                .param("status", "REJECTED")
                .param("remark", "15 days is too long for a new employee"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.approvalStatus", is("REJECTED")));

    // 3. Employee decides to withdraw instead of adjusting
    Map<String, Object> withdraw = Map.of(
        "timeOffDescription", "Withdrawing request as discussed",
        "resendRequest", false
    );

    mockMvc
        .perform(
            post("/timeOff/{taskKey}/update", 458L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(withdraw)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.resendRequest", is(false)));
  }

  @Test
  void scenario3_RejectedReworkedThenApproved() throws Exception {
    // 1. Start the request
    var mockEvt = Mockito.mock(io.camunda.zeebe.client.api.response.ProcessInstanceEvent.class);
    when(mockEvt.getProcessInstanceKey()).thenReturn(125L);
    when(mockEvt.getBpmnProcessId()).thenReturn("timeOffRequestProcess");
    when(mockEvt.getVersion()).thenReturn(1);
    when(zeebeService.startProcessByBpmnProcessId(Mockito.eq("timeOffRequestProcess"), any()))
        .thenReturn(mockEvt);


    TimeOff req = new TimeOff();
    req.setEmployeeName("Carol Wilson");
    req.setNumberOfDays(10);
    req.setTimeOffDescription("Family wedding and honeymoon");

    mockMvc
        .perform(
            post("/timeOff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.variables.approvalStatus", is("PENDING")));

    // 2. Initial rejection by HR
    mockMvc
        .perform(
            post("/timeOff/{taskKey}/approve", 459L)
                .param("status", "REJECTED")
                .param("remark", "Please split this into two separate requests"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.approvalStatus", is("REJECTED")));

    // 3. Employee adjusts and resends
    Map<String, Object> adjust = Map.of(
        "numberOfDays", 5,
        "timeOffDescription", "Wedding ceremony only - will request honeymoon separately",
        "resendRequest", true
    );

    mockMvc
        .perform(
            post("/timeOff/{taskKey}/update", 460L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adjust)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completed", is(true)))
        .andExpect(jsonPath("$.resendRequest", is(true)));

    // 4. Final approval after adjustment
    mockMvc
        .perform(
            post("/timeOff/{taskKey}/approve", 461L)
                .param("status", "APPROVED")
                .param("remark", "Approved for the wedding. Please submit honeymoon request separately."))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.approvalStatus", is("APPROVED")));
  }
}
