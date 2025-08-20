package io.camunda.timeoff.unit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

public class BpmnConfigTest {

  @Test
  void timeoff_bpmn_has_correct_structure() throws Exception {
  // Validate the production BPMN model
  Path path = Path.of("src/main/resources/time-off-process.bpmn");
    String xml = Files.readString(path, StandardCharsets.UTF_8);

    // Process id and name
    assertThat(xml, containsString("<process id=\"timeOffRequestProcess\""));
    assertThat(xml, containsString("name=\"timeOff Request Process\""));

    // User tasks with correct IDs and forms
  assertThat(xml, containsString("<userTask id=\"AdjustTimeOffTask\" name=\"Adjust TimeOff\""));
    assertThat(xml, containsString("<zeebe:formDefinition formId=\"AdjustTimeOff\""));
    assertThat(xml, containsString("<userTask id=\"ReviewTimeOffTask\" name=\"Review TimeOff\""));
    assertThat(xml, containsString("<zeebe:formDefinition formId=\"ReviewTimeOff\""));

    // Service task for email
  assertThat(xml, containsString("<serviceTask id=\"SendEmail\" name=\"Send Email\""));
  assertThat(xml, containsString("<zeebe:taskDefinition type=\"email\""));

    // Conditional flows
    assertThat(xml, containsString("<conditionExpression xsi:type=\"tFormalExpression\">=approvalStatus=\"APPROVED\"</conditionExpression>"));
    assertThat(xml, containsString("<conditionExpression xsi:type=\"tFormalExpression\">=approvalStatus!=\"APPROVED\"</conditionExpression>"));
    assertThat(xml, containsString("<conditionExpression xsi:type=\"tFormalExpression\">=resendRequest=true</conditionExpression>"));
    assertThat(xml, containsString("<conditionExpression xsi:type=\"tFormalExpression\">=resendRequest=false</conditionExpression>"));

    // Gateways
    assertThat(xml, containsString("<exclusiveGateway id=\"ApprovedGateway\" name=\"Approved?\""));
    assertThat(xml, containsString("<exclusiveGateway id=\"ResendGateway\" name=\"Resend?\""));

    // Start and end events
    assertThat(xml, containsString("<startEvent id=\"StartEvent\""));
    assertThat(xml, containsString("<endEvent id=\"GrantedEvent\" name=\"Granted\""));
    assertThat(xml, containsString("<endEvent id=\"WithdrawnEvent\" name=\"Withdrawn\""));
  }
}
