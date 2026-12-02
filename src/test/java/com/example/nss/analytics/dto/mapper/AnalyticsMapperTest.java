package com.example.nss.analytics.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.entity.MetadataResult;
import java.util.List;
import java.util.Map;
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

  @Test
  void mapsMetadataResult() {
    var metadata =
        mapper.toResponse(
            new MetadataResult(
                List.of(2026),
                Map.of("2026", List.of(1)),
                List.of("MUNICIPALITY"),
                List.of("ALL"),
                List.of("ALL"),
                List.of(new MetadataResult.MunicipalityOnlyScope("SIFA", 2026))));
    assertEquals(List.of(2026), metadata.availableYears());
    assertEquals("SIFA", metadata.municipalityOnlyScopes().getFirst().disease());
  }
}
