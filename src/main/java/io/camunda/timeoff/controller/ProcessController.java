package io.camunda.timeoff.controller;

import io.camunda.timeoff.service.ZeebeService;
import io.camunda.zeebe.client.api.response.DeploymentEvent;
import io.camunda.zeebe.client.api.response.ProcessInstanceEvent;
import io.camunda.zeebe.client.api.response.PublishMessageResponse;
import io.camunda.zeebe.client.api.response.SetVariablesResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class ProcessController {

  private final ZeebeService zeebeService;

  public ProcessController(ZeebeService zeebeService) {
    this.zeebeService = zeebeService;
  }

  // Health/topology helper
  @GetMapping("/topology/cluster-size")
  public Map<String, Object> getClusterSize() {
    return Map.of("clusterSize", zeebeService.getClusterSize());
  }

  // Start instance by BPMN process id (request body)
  @PostMapping("/processes/start")
  public ResponseEntity<?> startProcess(@RequestBody StartRequest req) {
    if (req == null || !StringUtils.hasText(req.bpmnProcessId())) {
      return ResponseEntity.badRequest().body(Map.of("error", "bpmnProcessId is required"));
    }
    ProcessInstanceEvent evt = zeebeService.startProcessByBpmnProcessId(req.bpmnProcessId(), req.variables());
    return ResponseEntity.status(HttpStatus.CREATED).body(instanceResponse(evt));
  }

  // Start instance by BPMN process id (path)
  @PostMapping("/processes/{bpmnProcessId}/start")
  public ResponseEntity<?> startProcessByPath(@PathVariable String bpmnProcessId,
                                              @RequestBody(required = false) Map<String, Object> variables) {
    if (!StringUtils.hasText(bpmnProcessId)) {
      return ResponseEntity.badRequest().body(Map.of("error", "bpmnProcessId is required"));
    }
    ProcessInstanceEvent evt = zeebeService.startProcessByBpmnProcessId(bpmnProcessId, variables);
    return ResponseEntity.status(HttpStatus.CREATED).body(instanceResponse(evt));
  }

  // Cancel a running process instance
  @DeleteMapping("/instances/{processInstanceKey}")
  public ResponseEntity<?> cancel(@PathVariable long processInstanceKey) {
    zeebeService.cancelProcessInstance(processInstanceKey);
    return ResponseEntity.noContent().build();
  }

  // Set variables on a given scope (process instance key or element instance key)
  @PostMapping("/instances/{elementInstanceKey}/variables")
  public ResponseEntity<?> setVariables(@PathVariable long elementInstanceKey,
                                        @RequestParam(name = "local", required = false, defaultValue = "false") boolean local,
                                        @RequestBody Map<String, Object> variables) {
    SetVariablesResponse resp = zeebeService.setVariables(elementInstanceKey, variables, local);
    return ResponseEntity.ok(Map.of(
        "key", resp.getKey(),
        "elementInstanceKey", elementInstanceKey,
        "local", local
    ));
  }

  // Deploy from classpath resource
  @PostMapping("/deploy/classpath")
  public ResponseEntity<?> deployClasspath(@RequestParam("resource") String resource) {
    if (!StringUtils.hasText(resource)) {
      return ResponseEntity.badRequest().body(Map.of("error", "resource is required"));
    }
    DeploymentEvent evt = zeebeService.deployFromClasspath(resource);
    return ResponseEntity.ok(Map.of(
        "deploymentKey", evt.getKey(),
        "processes", evt.getProcesses()
    ));
  }

  // Deploy by uploading a BPMN file
  @PostMapping(value = "/deploy/upload", consumes = {"multipart/form-data"})
  public ResponseEntity<?> deployUpload(@RequestParam("file") MultipartFile file,
                                        @RequestParam(value = "resourceName", required = false) String resourceName) throws Exception {
    if (file == null || file.isEmpty()) {
      return ResponseEntity.badRequest().body(Map.of("error", "file is required"));
    }
    String name = StringUtils.hasText(resourceName) ? resourceName : file.getOriginalFilename();
    DeploymentEvent evt = zeebeService.deployBytes(file.getBytes(), name != null ? name : "uploaded.bpmn");
    return ResponseEntity.ok(Map.of(
        "deploymentKey", evt.getKey(),
        "processes", evt.getProcesses()
    ));
  }

  private Map<String, Object> instanceResponse(ProcessInstanceEvent evt) {
    return Map.of(
        "processInstanceKey", evt.getProcessInstanceKey(),
        "processDefinitionKey", evt.getProcessDefinitionKey(),
        "bpmnProcessId", evt.getBpmnProcessId(),
        "version", evt.getVersion()
    );
  }

  public record StartRequest(String bpmnProcessId, Map<String, Object> variables) {}
  public record MessageRequest(String messageName, String correlationKey, Map<String, Object> variables, Long timeToLiveMillis) {}
}
