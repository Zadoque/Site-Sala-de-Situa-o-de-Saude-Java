package com.example.nss.analytics.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import org.junit.jupiter.api.Test;

class AnalyticsMapperTest {
  private final AnalyticsMapper mapper = new AnalyticsMapper();

  @Test
  void exportMappingPreservesOptionalFilterValuesAsNull() {
    var filter = mapper.toFilterRequest(new EpidemiologyExportRequest("DENG", 2026, 1, "municipality"));

    assertEquals(new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, null, null), filter);
  }

  @Test
  void geographyInputIsCaseInsensitive() {
    assertEquals(Geography.MUNICIPALITY, mapper.toGeography("municipality"));
  }
}
