# Time Off Request Example BPMN using Camunda  8 and Spring Boot

This repository demonstrates a simple Time Off approval process implemented with Spring Boot and Camunda Platform 8. You will:
- Run a local Zeebe broker via Docker
- Run the Spring Boot application connected to that broker
- Drive the TimeOff process end-to-end using the provided cURL commands

![TimeOff Request.png](images/TimeOff%20Request.png)

[Camunda Platform 8](https://camunda.com/products/cloud/) orchestrates the workflow; the application auto-deploys the BPMN model at startup.

## Requirements

Before getting started, make sure you have the following installed:

- **Java SDK 21 or higher** - Install via sing [SDKMAN!](https://sdkman.io/):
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

1) Start Zeebe locally via Docker Compose (from the project root):
```bash
docker compose up -d
```

2) Verify setup by running tests:
```bash
mvn test
```

3) Run the Spring Boot app with the localhost profile (uses src/main/resources/application.localhost.properties):
```bash
mvn -Dspring-boot.run.profiles=localhost spring-boot:run
```

4) Interact with the TimeOff API using cURL commands below (see section: "TimeOff Request API: interact via curl").

The following endpoints are fully functional in this basic setup:

### Create a TimeOff Request
```bash
curl -X POST 'http://localhost:8080/timeOff?user=Alice' \
  -H 'Content-Type: application/json' \
  -d '{
    "employeeName": "Alice",
    "numberOfDays": 3,
    "vacationDescription": "Family trip"
  }'
```

### Retrieve a TimeOff Request
```bash
curl "http://localhost:8080/timeOff/1"
```

The process instance will be created successfully, but the approval workflow requires additional infrastructure to handle user tasks properly.