package io.camunda.timeoff.unit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.when;

import io.camunda.timeoff.worker.EmailWorker;
import io.camunda.zeebe.client.api.response.ActivatedJob;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

public class EmailWorkerTest {

  @Test
  void email_worker_reads_message_content_without_error() {
    EmailWorker worker = new EmailWorker();
    ActivatedJob job = Mockito.mock(ActivatedJob.class);
    when(job.getVariablesAsMap()).thenReturn(Map.of("message_content", "Test message"));

    assertDoesNotThrow(() -> worker.sendEmail(job));
  }
}
