package com.example.nss.analytics.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.service.EpidemiologyService;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class EpidemiologyControllerTest {
  private final EpidemiologyService service = mock(EpidemiologyService.class);
  private final AuthRateLimiter rateLimiter = mock(AuthRateLimiter.class);
  private final EpidemiologyController controller =
      new EpidemiologyController(service, rateLimiter);

  @Test
  void bindsAndDelegatesFilterWithoutMappingInController() {
    var request =
        new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, null, null, null, null);
    var response = mock(AnalyticsResponse.class);
    when(service.query("REGION", request)).thenReturn(response);

    assertEquals(response, controller.region(null, request));
    verify(service).query("REGION", request);
  }

  @Test
  void delegatesCsvContentAndRetainsHttpDownloadHeaders() {
    var request = new EpidemiologyFilterRequest("DENG", 2026, 1, "F", "20_39", "3301009", null);
    byte[] content = "csv".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    when(service.export("municipality", request, "fingerprint")).thenReturn(content);

    var response = controller.export("municipality", request, "fingerprint");

    assertArrayEquals(content, response.getBody());
    assertEquals(
        "text/csv; charset=UTF-8", response.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
    assertEquals(
        "attachment; filename=epidemiology.csv",
        response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
    verify(service).export("municipality", request, "fingerprint");
  }
}
