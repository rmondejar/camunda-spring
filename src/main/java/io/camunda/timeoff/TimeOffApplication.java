package io.camunda.timeoff;

import io.camunda.zeebe.spring.client.annotation.Deployment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@Deployment(resources = {"classpath*:*.bpmn", "classpath*:*.form"})
public class TimeOffApplication {

  public static void main(String[] args) {
    SpringApplication.run(TimeOffApplication.class, args);
  }
}
