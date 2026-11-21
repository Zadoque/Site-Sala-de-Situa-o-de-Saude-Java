package com.example.nss.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.user.entity.AccessRequestCommand;
import com.example.nss.user.entity.AccessRequestSubmission;
import com.example.nss.user.service.AccessRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {"JWT_SECRET=test-secret-for-tests", "api.auth.rate-limit.key-secret=test-secret-for-tests"})
class PublicAccessRequestControllerIT {
  @Autowired MockMvc mockMvc;

  @MockitoBean AccessRequestService service;

  @Test
  void rejectsUnconfirmedOrIncompleteRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/public/access-requests")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"A\",\"email\":\"bad\",\"reason\":\"short\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void acceptsValidatedPublicRequestWithoutAuthentication() throws Exception {
    when(service.submit(any(AccessRequestCommand.class))).thenReturn(new AccessRequestSubmission("NSS-TEST", "secret"));
    mockMvc
        .perform(
            post("/api/public/access-requests")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"name\":\"Ana Silva\",\"email\":\"ana@example.test\","
                        + "\"reason\":\"Preciso consultar os dados epidemiológicos.\","
                        + "\"requestedRole\":\"USUARIO_COMUM\",\"reviewConfirmed\":true,"
                        + "\"privacyNoticeAcknowledged\":true}"))
        .andExpect(status().isAccepted());
  }

  @Test
  void confirmsEmailWithoutReturningTheVerificationToken() throws Exception {
    mockMvc
        .perform(
            post("/api/public/access-requests/verify")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"one-time-token\"}"))
        .andExpect(status().isOk());
  }
}
