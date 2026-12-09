package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.nss.shared.exception.MailDeliveryException;
import com.example.nss.shared.service.MailService;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class Smtp550DeliveryIT {
  @Test
  void sanitizesARealSmtp550Rejection() throws Exception {
    try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
      var executor = Executors.newSingleThreadExecutor();
      var served =
          executor.submit(
              () -> {
                try {
                  serve550(server);
                } catch (Exception exception) {
                  throw new RuntimeException(exception);
                }
              });
      try {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(InetAddress.getLoopbackAddress().getHostAddress());
        sender.setPort(server.getLocalPort());
        sender.getJavaMailProperties().put("mail.smtp.connectiontimeout", "2000");
        sender.getJavaMailProperties().put("mail.smtp.timeout", "2000");
        sender.getJavaMailProperties().put("mail.smtp.writetimeout", "2000");

        MailDeliveryException exception =
            assertThrows(
                MailDeliveryException.class,
                () ->
                    new MailService(sender)
                        .sendTextRequired("recipient@nss.test", "teste", "corpo"));
        assertEquals(
            "Não foi possível enviar o e-mail. Verifique a configuração SMTP.",
            exception.getMessage());
        assertEquals(true, exception.isPermanentSmtpFailure());
        served.get(5, TimeUnit.SECONDS);
      } finally {
        executor.shutdownNow();
      }
    }
  }

  private static void serve550(ServerSocket server) throws Exception {
    try (Socket socket = server.accept();
        BufferedReader input =
            new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
        BufferedWriter output =
            new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.US_ASCII))) {
      reply(output, "220 localhost test SMTP");
      String line;
      while ((line = input.readLine()) != null) {
        String command = line.toUpperCase(java.util.Locale.ROOT);
        if (command.startsWith("EHLO")
            || command.startsWith("HELO")
            || command.startsWith("MAIL FROM")) {
          reply(output, "250 localhost");
        } else if (command.startsWith("RCPT TO")) {
          reply(output, "550 5.1.1 recipient rejected");
        } else if (command.startsWith("QUIT")) {
          reply(output, "221 bye");
          return;
        } else {
          reply(output, "250 ok");
        }
      }
    }
  }

  private static void reply(BufferedWriter output, String value) throws Exception {
    output.write(value);
    output.write("\r\n");
    output.flush();
  }
}
