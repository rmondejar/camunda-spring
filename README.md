# Time Off Request Example BPMN using Camunda 8 and Spring Boot

This repository demonstrates a simple Time Off approval process implemented with Spring Boot and Camunda Platform 8.
You will:
- Run a local Zeebe broker using Docker
- Run the Spring Boot application connected to that broker
- Drive the Time Off process end-to-end using the provided cURL commands

![TimeOff Request.png](images/TimeOff%20Request.png)

[Camunda Platform 8](https://camunda.com/products/cloud/) orchestrates the workflow. The BPMN model (`time-off-process.bpmn`) and user task forms (`*.form`) are auto-deployed.

## Requirements

Before getting started, make sure you have the following installed:

- **Java SDK 21 or higher** - Install via [SDKMAN!](https://sdkman.io/):
  ```bash
  # Install SDKMAN!
  curl -s "https://get.sdkman.io" | bash
  
  # Install Java 21 (or latest LTS)
  sdk install java 21.0.8-tem   # Eclipse Temurin 21
  ```
- **Apache Maven 3.6+** - Install via SDKMAN:
  ```bash
  sdk install maven
  ```
- **Docker & Docker Compose** - [Get Docker](https://docs.docker.com/get-docker/)

## Quickstart

1) Verify the BPMN process and the glue code by running tests:
```bash
mvn test
```

2) Start Camunda 8 orchestration components locally (versions are pinned in `.env` to avoid incompatibilities): Zeebe, Tasklist, Operate, and Connectors
```bash
docker compose up -d
```

3) Run the Spring Boot app with the localhost profile (uses `application.localhost.properties`):
```bash
mvn -Dspring-boot.run.profiles=localhost spring-boot:run
```

4) Create and interact with a Time Off request via REST endpoints:

### Create a Time Off Request
```bash
curl -X POST 'http://localhost:8080/timeOff?user=Alice' \
  -H 'Content-Type: application/json' \
  -d '{
    "employeeName": "Alice",
    "numberOfDays": 3,
    "vacationDescription": "Family trip"
  }'
```
Sample response:
```json
{"version":1,"bpmnProcessId":"timeOffRequestProcess","processInstanceKey":2251799813685255,"variables":{"user":"Alice","numberOfDays":3,"employeeName":"Alice","approvalStatus":"PENDING","resendRequest":false,"timeOffDescription":"Family trip","approvalRemark":""},"id":1}
```

### Retrieve a Time Off Request
```bash
curl "http://localhost:8080/timeOff/1"
```
Sample response:
```json
{"employeeName":"Alice","numberOfDays":3,"timeOffDescription":"Family trip","approvalStatus":"PENDING","approvalRemark":"","resendRequest":false,"processInstanceId":"2251799813685255"}
```

### Use Operate and Tasklist

The process instance should now appear in Camunda Operate: http://localhost:8081/ (demo/demo).

5) In Tasklist (http://localhost:8082/, demo/demo), assign the 'Review Time Off' user task to yourself, approve the request, and complete the task.

6) In the Spring Boot app logs, you should see the following message:

Sending email with message content: Time Off Request for Alice:
Days: 3
Description: sdfsdfsdf
Status: APPROVED

And in Operate, the process should be marked as completed: http://localhost:8081/

### Retrieve the Time Off Request again to check the variables
```bash
curl "http://localhost:8080/timeOff/1"
```
Sample response:
```json
{"employeeName":"Alice","numberOfDays":3,"timeOffDescription":"Family trip","approvalStatus":"APPROVED","approvalRemark":"","resendRequest":false,"processInstanceId":"2251799813685255"}
```