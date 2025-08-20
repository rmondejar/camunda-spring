package io.camunda.timeoff.service;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.camunda.zeebe.client.ZeebeClient;
import io.camunda.zeebe.client.api.response.ActivatedJob;
import io.camunda.zeebe.client.api.worker.JobWorker;
import io.camunda.zeebe.model.bpmn.Bpmn;
import io.camunda.zeebe.spring.client.event.ZeebeClientClosingEvent;
import io.camunda.zeebe.spring.client.event.ZeebeClientCreatedEvent;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import io.camunda.timeoff.model.UserTask;

@Service
public class TaskService {
  private static final String ORIGINAL_KEY = "originalKey";
  private static final Logger LOG = LoggerFactory.getLogger(TaskService.class);
  private static final Duration REFRESH_DURATION = Duration.ofSeconds(15);
  private final Map<Long, UserTask> userTasks = new ConcurrentHashMap<>();
  private final Map<LocalDateTime, List<Long>> timeouts = new ConcurrentHashMap<>();
  private final ZeebeClient zeebeClient;
  private JobWorker userTaskWorker;

  public TaskService(
      ZeebeClient zeebeClient) {
    this.zeebeClient = zeebeClient;
  }

  private void add(UserTask userTask, Duration timeToLive) {
    removeTimedOutTasks();
    LOG.info("Adding task {}", userTask.getKey());
    userTasks.put(userTask.getKey(), userTask);
    userTasks.put(userTask.getOriginalKey(), userTask);
    timeouts
        .computeIfAbsent(LocalDateTime.now().plus(timeToLive), x -> new ArrayList<>())
        .addAll(Arrays.asList(userTask.getKey(), userTask.getOriginalKey()));
  }

  private void remove(Long key) {
    LOG.info("Removing task {}", key);
    userTasks.remove(key);
    timeouts.forEach((timestamp, keys) -> keys.remove(key));
  }

  public void complete(Long key, ObjectNode variables) {
    UserTask userTask = getUserTask(key);
    assert userTask != null;
    // For the simplified PTO example, just complete the user task with provided variables
    zeebeClient.newCompleteCommand(userTask.getKey()).variables(variables).send().join();
    // Remove the task from in-memory storage
    remove(userTask.getKey());
    remove(userTask.getOriginalKey());
  }

  public List<UserTask> getUserTasks() {
    removeTimedOutTasks();
    return userTasks.values().stream().distinct().toList();
  }

  public UserTask getUserTask(Long key) {
    removeTimedOutTasks();
    return userTasks.get(key);
  }

  private void removeTimedOutTasks() {
    timeouts.entrySet().stream()
        .filter(e -> e.getKey().isBefore(LocalDateTime.now()))
        .peek(e -> timeouts.remove(e.getKey()))
        .flatMap(e -> e.getValue().stream())
        .forEach(this::remove);
  }

  @EventListener(ZeebeClientCreatedEvent.class)
  public void start() {
    userTaskWorker =
        zeebeClient
            .newWorker()
            .jobType("io.camunda.zeebe:userTask")
            .handler((client, job) -> add(createUserTask(job), REFRESH_DURATION.plusSeconds(10)))
            .timeout(REFRESH_DURATION)
            .name("UserTaskWorker")
            .open();
  }

  private UserTask createUserTask(ActivatedJob job) {
    UserTask userTask = new UserTask();
    userTask.setElementId(job.getElementId());
    userTask.setElementInstanceKey(job.getElementInstanceKey());
    userTask.setKey(job.getKey());
    userTask.setTaskName(getTaskName(job.getElementId()));
    userTask.setVariables(job.getVariablesAsType(ObjectNode.class));
    userTask.setProcessInstanceKey(job.getProcessInstanceKey());
    userTask.setOriginalKey(
        (Long)
            job.getVariablesAsMap()
                .getOrDefault(getOriginalKeyVariableName(userTask), job.getKey()));
    return userTask;
  }

  private String getOriginalKeyVariableName(UserTask userTask) {
    return userTask.getElementId() + ":" + ORIGINAL_KEY;
  }

  private String getTaskName(String taskId) {
    try (InputStream in =
        getClass().getClassLoader().getResourceAsStream("time-off-process.bpmn")) {
      if (in == null) {
        LOG.warn("BPMN resource 'time-off-process.bpmn' not found on classpath; returning element id as name for {}", taskId);
        return taskId; // graceful fallback
      }
      var element = Bpmn.readModelFromStream(in)
          .getDocument()
          .getElementById(taskId);
      if (element == null) {
        LOG.warn("Element with id {} not found in BPMN; returning id as name", taskId);
        return taskId;
      }
      return element.getAttribute("name");
    } catch (IOException e) {
      throw new RuntimeException(e);
    }
  }

  @EventListener(ZeebeClientClosingEvent.class)
  public void stop() {
    if (userTaskWorker != null) {
      userTaskWorker.close();
      userTaskWorker = null;
    }
  }
}
