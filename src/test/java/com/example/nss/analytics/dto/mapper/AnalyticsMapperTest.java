package com.example.nss.analytics.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.CoverageStatus;
import com.example.nss.analytics.entity.Geography;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AnalyticsMapperTest {
  private final AnalyticsMapper mapper = new AnalyticsMapper();

  @Test
  void exportMappingPreservesOptionalFilterValuesAsNull() {
    var filter =
        mapper.toFilterRequest(new EpidemiologyExportRequest("DENG", 2026, 1, "municipality"));

    assertEquals(new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, null, null), filter);
  }

  @Test
  void geographyInputIsCaseInsensitive() {
    assertEquals(Geography.MUNICIPALITY, mapper.toGeography("municipality"));
  }

  @Test
  void mapsComputedValuesIntoResponseWithoutChangingTheirMeaning() {
    Instant extractedAt = Instant.parse("2026-01-01T00:00:00Z");
    var response =
        mapper.toAnalyticsResponse(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest("DENG", 2026, 1, "F", null, null, null),
            10L,
            CoverageStatus.PARTIAL,
            7L,
            3L,
            "MUNICIPALITY_ONLY",
            "NOTIFICATION_UNIT_NOT_PROVIDED_BY_SOURCE",
            java.util.List.of(),
            extractedAt,
            extractedAt);

    assertEquals("DENG", response.filters().disease());
    assertEquals(7L, response.coverage().mappedNotificationsTotal());
    assertEquals("MUNICIPALITY_ONLY", response.coverage().territorialLevel());
    assertEquals(extractedAt, response.sourceExtractedAt());
  }

  @Test
  void mapsCatalogEntriesAndUnmappedNeighborhoodDisplayNames() {
    var item =
        mapper.toTerritoryItem("3301", "Centro", 5L, null);
    var neighborhood = mapper.toUnmappedNeighborhood("CNES_BAIRRO:3301009:Lago%20Azul", 2L, "D1");

    assertEquals("Centro", item.name());
    assertEquals("Lago Azul", neighborhood.name());
    assertEquals("D1", neighborhood.parentDistrictId());
  }
}
