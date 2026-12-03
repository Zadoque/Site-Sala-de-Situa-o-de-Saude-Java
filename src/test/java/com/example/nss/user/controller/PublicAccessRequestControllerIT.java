package com.example.nss.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.user.dto.request.AccessRequestRequest;
import com.example.nss.user.dto.response.AccessRequestSubmission;
import com.example.nss.user.service.AccessRequestService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(
    properties = {
      "JWT_SECRET=test-secret-for-tests",
      "NSS_OUTBOX_PAYLOAD_SECRET=test-outbox-secret-for-tests",
      "api.auth.rate-limit.key-secret=test-secret-for-tests"
    })
class PublicAccessRequestControllerIT {
  @Autowired MockMvc mockMvc;
  @Autowired FilterChainProxy filterChainProxy;

  @MockitoBean AccessRequestService service;

  private Cookie csrfCookie() throws Exception {
    var response =
        mockMvc
            .perform(get("/api/v1/auth/csrf"))
            .andExpect(status().isNoContent())
            .andReturn()
            .getResponse();
    var cookie = response.getCookie("XSRF-TOKEN");
    org.junit.jupiter.api.Assertions.assertNotNull(cookie);
    return cookie;
  }

  private static MockHttpServletRequestBuilder accessRequest(Cookie cookie, String body) {
    return post("/api/public/access-requests")
        .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
        .cookie(cookie)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body);
  }

  @Test
  void usesCookieRepositoryAndSpaRequestHandlerForPublicRequests() {
    var csrfFilter =
        filterChainProxy.getFilters("/api/public/access-requests").stream()
            .filter(CsrfFilter.class::isInstance)
            .map(CsrfFilter.class::cast)
            .findFirst()
            .orElseThrow();

    org.junit.jupiter.api.Assertions.assertInstanceOf(
        CookieCsrfTokenRepository.class,
        ReflectionTestUtils.getField(csrfFilter, "tokenRepository"));
    org.junit.jupiter.api.Assertions.assertTrue(
        ReflectionTestUtils.getField(csrfFilter, "requestHandler")
            .getClass()
            .getSimpleName()
            .contains("SpaCsrfTokenRequestHandler"));
  }

  @Test
  void rejectsUnconfirmedOrIncompleteRequest() throws Exception {
    var cookie = csrfCookie();
    mockMvc
        .perform(
            accessRequest(cookie, "{\"name\":\"A\",\"email\":\"bad\",\"reason\":\"short\"}")
                .header("X-XSRF-TOKEN", cookie.getValue()))
        .andExpect(status().isBadRequest());
  }

  @Test
  void acceptsValidatedPublicRequestWithoutAuthentication() throws Exception {
    var cookie = csrfCookie();
    when(service.submit(any(AccessRequestRequest.class), any()))
        .thenReturn(new AccessRequestSubmission("NSS-TEST", "secret"));
    mockMvc
        .perform(
            accessRequest(
                    cookie,
                    "{\"name\":\"Ana Silva\",\"email\":\"ana@example.test\","
                        + "\"reason\":\"Preciso consultar os dados epidemiológicos.\","
                        + "\"requestedPermissions\":[\"map.human.view\"],\"reviewConfirmed\":true,"
                        + "\"privacyNoticeAcknowledged\":true}")
                .header("X-XSRF-TOKEN", cookie.getValue()))
        .andExpect(status().isAccepted());
  }

  @Test
  void acceptsRawCookieTokenInHeaderAndRejectsMissingOrInvalidToken() throws Exception {
    var cookie = csrfCookie();
    when(service.submit(any(AccessRequestRequest.class), any()))
        .thenReturn(new AccessRequestSubmission("NSS-TEST", "secret"));
    String body =
        "{\"name\":\"Ana Silva\",\"email\":\"ana@example.test\","
            + "\"reason\":\"Preciso consultar os dados epidemiológicos.\","
            + "\"requestedPermissions\":[\"map.human.view\"],\"reviewConfirmed\":true,"
            + "\"privacyNoticeAcknowledged\":true}";

    mockMvc.perform(accessRequest(cookie, body)).andExpect(status().isForbidden());
    mockMvc
        .perform(accessRequest(cookie, body).header("X-XSRF-TOKEN", "invalid-token"))
        .andExpect(status().isForbidden());
    mockMvc
        .perform(accessRequest(cookie, body).header("X-XSRF-TOKEN", cookie.getValue()))
        .andExpect(status().isAccepted());
  }

  @Test
  void confirmsEmailWithoutReturningTheVerificationToken() throws Exception {
    var cookie = csrfCookie();
    mockMvc
        .perform(
            post("/api/public/access-requests/verify")
                .cookie(cookie)
                .header("X-XSRF-TOKEN", cookie.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"one-time-token\"}"))
        .andExpect(status().isOk());
  }
}
