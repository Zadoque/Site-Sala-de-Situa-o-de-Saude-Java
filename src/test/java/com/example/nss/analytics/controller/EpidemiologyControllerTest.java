package com.example.nss.analytics.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.service.EpidemiologyService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class EpidemiologyControllerTest {
  private final EpidemiologyService service = mock(EpidemiologyService.class);
  private final EpidemiologyController controller = new EpidemiologyController(service);

  @Test
  void bindsAndDelegatesFilterWithoutMappingInController() {
    var request =
        new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, null, null, null, null);
    var response = mock(AnalyticsResponse.class);
    when(service.query("REGION", request)).thenReturn(response);

    assertEquals(response, controller.region(request));
    verify(service).query("REGION", request);
  }

  @Test
  void delegatesCsvContentAndRetainsHttpDownloadHeaders() {
    var request = new EpidemiologyExportRequest("DENG", 2026, 1, "municipality");
    byte[] content = "csv".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    when(service.export(any(EpidemiologyExportRequest.class))).thenReturn(content);

    var response = controller.export(request);

    assertArrayEquals(content, response.getBody());
    assertEquals(
        "text/csv; charset=UTF-8", response.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
    assertEquals(
        "attachment; filename=epidemiology.csv",
        response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
    verify(service).export(request);
  }
}
