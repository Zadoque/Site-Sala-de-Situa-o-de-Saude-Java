package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.shared.service.MailService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class MailpitDeliveryIT {
  @Container
  static final GenericContainer<?> MAILPIT =
      new GenericContainer<>("axllent/mailpit:v1.21.8").withExposedPorts(1025, 8025);

  @Test
  void deliversMessageThroughEphemeralMailpitSmtp() throws Exception {
    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost(MAILPIT.getHost());
    sender.setPort(MAILPIT.getMappedPort(1025));
    new MailService(sender).sendText("recipient@nss.test", "NSS teste", "corpo sem dados clínicos");

    HttpRequest request =
        HttpRequest.newBuilder()
            .uri(
                URI.create(
                    "http://"
                        + MAILPIT.getHost()
                        + ":"
                        + MAILPIT.getMappedPort(8025)
                        + "/api/v1/messages"))
            .GET()
            .build();
    HttpResponse<String> response =
        HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    assertTrue(response.statusCode() == 200 && response.body().contains("recipient@nss.test"));
    assertTrue(response.body().contains("NSS teste"));
  }
}
