package io.camunda.timeoff.service;

import io.camunda.zeebe.client.ZeebeClient;
import io.camunda.zeebe.client.api.response.DeploymentEvent;
import io.camunda.zeebe.client.api.response.ProcessInstanceEvent;
import io.camunda.zeebe.client.api.response.PublishMessageResponse;
import io.camunda.zeebe.client.api.response.SetVariablesResponse;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Map;
import java.util.Objects;

@Service
public class ZeebeService {

  private final ZeebeClient client;

  public ZeebeService(ZeebeClient client) {
    this.client = client;
  }

  public ZeebeClient getClient() {
    return this.client;
  }

  // Deploy a BPMN resource from the classpath
  public DeploymentEvent deployFromClasspath(String classpathResource) {
    Objects.requireNonNull(classpathResource, "classpathResource");
    return client
        .newDeployResourceCommand()
        .addResourceFromClasspath(classpathResource)
        .send()
        .join();
  }

  // Deploy a BPMN model from bytes with a given resource name
  public DeploymentEvent deployBytes(byte[] bpmnBytes, String resourceName) {
    Objects.requireNonNull(bpmnBytes, "bpmnBytes");
    Objects.requireNonNull(resourceName, "resourceName");
    return client
        .newDeployResourceCommand()
        .addResourceBytes(bpmnBytes, resourceName)
        .send()
        .join();
  }

  // Deploy a BPMN model from an InputStream
  public DeploymentEvent deployStream(InputStream bpmnStream, String resourceName) {
    Objects.requireNonNull(bpmnStream, "bpmnStream");
    Objects.requireNonNull(resourceName, "resourceName");
    return client
        .newDeployResourceCommand()
        .addResourceStream(bpmnStream, resourceName)
        .send()
        .join();
  }

  // Start a new process instance by BPMN process id (recommended)
  public ProcessInstanceEvent startProcessByBpmnProcessId(String bpmnProcessId, Map<String, Object> variables) {
    Objects.requireNonNull(bpmnProcessId, "bpmnProcessId");
    return client
        .newCreateInstanceCommand()
        .bpmnProcessId(bpmnProcessId)
        .latestVersion()
        .variables(variables == null ? Map.of() : variables)
        .send()
        .join();
  }

  // Start a new process instance by process definition key
  public ProcessInstanceEvent startProcessByDefinitionKey(long processDefinitionKey, Map<String, Object> variables) {
    return client
        .newCreateInstanceCommand()
        .processDefinitionKey(processDefinitionKey)
        .variables(variables == null ? Map.of() : variables)
        .send()
        .join();
  }

  // Set variables on a given scope (process instance key or element instance key). If local is true, only on the scope.
  public SetVariablesResponse setVariables(long elementInstanceKey, Map<String, Object> variables, boolean local) {
    Objects.requireNonNull(variables, "variables");
    return client
        .newSetVariablesCommand(elementInstanceKey)
        .variables(variables)
        .local(local)
        .send()
        .join();
  }

  // Cancel a running process instance
  public void cancelProcessInstance(long processInstanceKey) {
    client
        .newCancelInstanceCommand(processInstanceKey)
        .send()
        .join();
  }

  // Simple connectivity helper: returns the number of brokers in the topology
  public int getClusterSize() {
    return client.newTopologyRequest().send().join().getBrokers().size();
  }
}
