package com.example.nss.analytics.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.dto.mapper.AnalyticsMapper;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.entity.AnalyticsResult;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.service.EpidemiologyService;
import com.example.nss.analytics.security.HumanAnalyticsAuthorization;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class EpidemiologyControllerTest {
  @Mock EpidemiologyService service;
  @Mock AnalyticsMapper mapper;
  @Mock HumanAnalyticsAuthorization grantScope;

  @Test
  void sanitizesFormulaLikeCellsInCsvExport() {
    var response =
        new AnalyticsResponse(
            "notifications",
            Geography.MUNICIPALITY,
            null,
            4L,
            null,
            List.of(new AnalyticsResponse.TerritoryItem("+3300000", "=HYPERLINK(\"x\")", 4L, null)),
            null,
            null);
    when(service.query(any(Geography.class), any())).thenReturn(mock(AnalyticsResult.class));
    when(mapper.toResponse(any(AnalyticsResult.class))).thenReturn(response);

    var result =
        new EpidemiologyController(service, mapper, grantScope)
            .export("DENG", 2026, 1, "municipality", mock(Authentication.class));

    String csv = new String(result.getBody(), java.nio.charset.StandardCharsets.UTF_8);
    String sanitizedCode = "'" + "+3300000";
    assertTrue(csv.contains("," + sanitizedCode + ","));
    assertTrue(csv.contains("'=HYPERLINK(\"x\")"));
  }
}
