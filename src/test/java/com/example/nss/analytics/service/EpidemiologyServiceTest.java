package com.example.nss.analytics.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.example.nss.analytics.dto.mapper.AnalyticsMapper;
import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.TerritoryItemResponse;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.repository.AnalyticsResponseCache;
import com.example.nss.analytics.repository.DiseaseRow;
import com.example.nss.analytics.repository.EpidemiologyRepository;
import com.example.nss.analytics.repository.EpidemiologyTotals;
import com.example.nss.analytics.repository.MetadataCatalogRow;
import com.example.nss.analytics.repository.PublicationMetadataRow;
import com.example.nss.analytics.repository.TerritoryAggregate;
import com.example.nss.analytics.repository.TerritoryCatalog;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EpidemiologyServiceTest {
  @Mock EpidemiologyRepository repository;
  @Mock TerritoryCatalog catalog;
  @Spy AnalyticsMapper mapper = new AnalyticsMapper();
  @Mock AnalyticsResponseCache cache;
  @InjectMocks EpidemiologyService service;

  @Test
  void totalOfficialIsNotCalculatedFromVisibleItems() {
    when(repository.totals(any(), eq(Geography.DISTRICT), any()))
        .thenReturn(new EpidemiologyTotals(10L, 7L));
    when(repository.aggregate(any(), eq(Geography.DISTRICT), any()))
        .thenReturn(List.of(new TerritoryAggregate("CG_DIST_SEDE", 7L)));

    AnalyticsResponse response =
        service.query(
            Geography.DISTRICT,
            new EpidemiologyFilterRequest("DENG", 2026, 3, null, null, "3301009", null));

    assertEquals(10L, response.totalNotifications());
    assertEquals(7L, response.coverage().mappedNotificationsTotal());
    assertEquals(3L, response.coverage().unmappedNotificationsTotal());
    assertEquals("PARTIAL", response.coverage().status().name());
  }

  @Test
  void exportDelegatesFilterParsingAndQuotesFormulaLikeCells() {
    var request =
        new com.example.nss.analytics.dto.request.EpidemiologyExportRequest(
            "DENG", 2026, 1, "municipality");
    var filter = new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, "3300000", null);
    when(mapper.toGeography("municipality")).thenReturn(Geography.MUNICIPALITY);
    when(mapper.toFilterRequest(request)).thenReturn(filter);
    when(catalog.forGeography("3300000", null, "MUNICIPALITY"))
        .thenReturn(
            List.of(
                new TerritoryCatalog.Entry(
                    "33,\"x\"",
                    "=HYPERLINK(\"x\")\nnext",
                    "MUNICIPALITY",
                    "33,\"x\"",
                    null,
                    "AVAILABLE")));
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(1L, 1L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any())).thenReturn(List.of());

    String csv = new String(service.export(request), java.nio.charset.StandardCharsets.UTF_8);

    assertTrue(csv.startsWith("\uFEFFmetric,"));
    assertTrue(csv.contains("\"33,\"\"x\"\"\""));
    assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\nnext\""));
  }

  @Test
  void fullyUnmappedMunicipalitySignalsMunicipalityOnlySource() {
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(7305L, 0L));
    when(repository.notificationUnitTotals(any())).thenReturn(new EpidemiologyTotals(7305L, 0L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any())).thenReturn(List.of());

    AnalyticsResponse response =
        service.query(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest("SIFA", 2025, null, null, null, "3304557", null));

    assertEquals("MUNICIPALITY_ONLY", response.coverage().territorialLevel());
    assertEquals("NOTIFICATION_UNIT_NOT_PROVIDED_BY_SOURCE", response.coverage().reason());
  }

  @Test
  void neighborhoodWithoutDistrictIsUnavailable() {
    AnalyticsResponse response =
        service.query(
            Geography.NEIGHBORHOOD,
            new EpidemiologyFilterRequest("DENG", null, null, null, null, "3301009", null));

    assertNull(response.totalNotifications());
    assertEquals("UNAVAILABLE", response.coverage().status().name());
    assertTrue(response.items().isEmpty());
    verifyNoInteractions(repository);
  }

  @Test
  void cacheHitUsesAllFilterDimensionsAndAvoidsRepositoryAccess() {
    var filter = new EpidemiologyFilterRequest("DENG", 2026, 3, "M", "20_39", "3301009", "CG_DIST");
    var cached = service.unavailable(Geography.DISTRICT, filter);
    service.setCache(cache);
    when(cache.get("DISTRICT|DENG|2026|3|M|20_39|3301009|CG_DIST|null|null")).thenReturn(cached);

    assertSame(cached, service.query(Geography.DISTRICT, filter));
    verify(cache).get("DISTRICT|DENG|2026|3|M|20_39|3301009|CG_DIST|null|null");
    verifyNoInteractions(repository, catalog);
  }

  @Test
  void nationalIntramunicipalDrilldownUsesTheNationalCatalog() {
    when(catalog.forGeography("3302205", null, "DISTRICT"))
        .thenReturn(
            List.of(
                new TerritoryCatalog.Entry(
                    "IBGE_DIST_330220505", "Itaperuna", "DISTRICT", "3302205", null, "AVAILABLE")));
    when(repository.totals(any(), eq(Geography.DISTRICT), any()))
        .thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.aggregate(any(), eq(Geography.DISTRICT), any())).thenReturn(List.of());

    AnalyticsResponse response =
        service.query(
            Geography.DISTRICT,
            new EpidemiologyFilterRequest("DENG", null, null, null, null, "3302205", null));

    assertEquals(0L, response.totalNotifications());
    assertEquals("AVAILABLE", response.coverage().status().name());
    assertEquals(1, response.items().size());
    verify(repository).totals(any(), eq(Geography.DISTRICT), any());
  }

  @Test
  void nationalMunicipalityListKeepsRegionFilterAfterCatalogLoad() {
    when(catalog.forGeography(null, null, "MUNICIPALITY"))
        .thenReturn(
            List.of(
                new TerritoryCatalog.Entry(
                    "3301009", "Rio", "MUNICIPALITY", "33", null, "AVAILABLE"),
                new TerritoryCatalog.Entry(
                    "5300108", "Brasilia", "MUNICIPALITY", "53", null, "AVAILABLE")));
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any())).thenReturn(List.of());

    AnalyticsResponse response =
        service.query(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest("DENG", 2024, null, null, null, null, null, null, "SE"));

    assertEquals(
        List.of("3301009"), response.items().stream().map(TerritoryItemResponse::code).toList());
    verify(catalog, times(1)).forGeography(null, null, "MUNICIPALITY");
  }

  @Test
  void unavailableCreatesAnExplicitUnavailableResponse() {
    AnalyticsResponse response =
        service.unavailable(
            Geography.DISTRICT,
            new EpidemiologyFilterRequest("DENG", 2026, null, null, null, "3301009", null));

    assertNull(response.totalNotifications());
    assertEquals("UNAVAILABLE", response.coverage().status().name());
    assertTrue(response.items().isEmpty());
  }

  @Test
  void availableZeroIsDifferentFromUnavailable() {
    when(repository.totals(any(), eq(Geography.DISTRICT), any()))
        .thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.aggregate(any(), eq(Geography.DISTRICT), any())).thenReturn(List.of());

    AnalyticsResponse response =
        service.query(
            Geography.DISTRICT,
            new EpidemiologyFilterRequest("DENG", 2026, null, null, "20_39", "3301009", null));

    assertEquals(0L, response.totalNotifications());
    assertEquals("AVAILABLE", response.coverage().status().name());
  }

  @Test
  void metadataIsGroupedByYearAndDiseasesKeepRepositoryOrder() {
    when(repository.metadataCatalog())
        .thenReturn(
            List.of(
                new MetadataCatalogRow("DENG", 2024, List.of(2, 1, 2), false),
                new MetadataCatalogRow("DENG", 2026, List.of(3), false),
                new MetadataCatalogRow("SIFA", 2025, List.of(1), true)));
    when(repository.diseases())
        .thenReturn(List.of(new DiseaseRow("DENG", "Dengue"), new DiseaseRow("COVID", "Covid-19")));
    when(repository.publicationFingerprint()).thenReturn("fingerprint-2026");

    assertEquals(List.of("DENG", "COVID"), service.diseases());
    assertEquals(List.of(2024, 2025, 2026), service.metadata().availableYears());
    assertEquals(List.of(1, 2), service.metadata().availableMonthsByYear().get("2024"));
    assertEquals(List.of(1), service.metadata().availableMonthsByYear().get("2025"));
    assertEquals("fingerprint-2026", service.metadata().publicationFingerprint());
    assertEquals("SIFA", service.metadata().municipalityOnlyScopes().getFirst().disease());
  }

  @Test
  void exportUsesPublicationFingerprintInsteadOfSourceTimestamp() {
    TerritoryCatalog.Entry municipality =
        new TerritoryCatalog.Entry(
            "3301009", "Campos", "MUNICIPALITY", "3301009", null, "AVAILABLE");
    when(catalog.forGeography(null, null, "MUNICIPALITY")).thenReturn(List.of(municipality));
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(1L, 1L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(List.of(new TerritoryAggregate("3301009", 1L)));
    when(repository.notificationUnitTotals(any())).thenReturn(new EpidemiologyTotals(1L, 1L));
    when(repository.publicationMetadata(any()))
        .thenReturn(
            new PublicationMetadataRow(
                Instant.parse("2026-12-03T00:00:00Z"), Instant.parse("2026-12-03T01:00:00Z")));
    when(repository.publicationFingerprint()).thenReturn("fingerprint-2026");

    String csv =
        new String(
            service.export(new EpidemiologyExportRequest("RAIV", 2026, 1, "MUNICIPALITY")),
            StandardCharsets.UTF_8);

    assertTrue(csv.contains("notifications,ANALYTICS_GOLD,fingerprint-2026,3301009,Campos,1,"));
    assertFalse(csv.contains("2026-12-03T00:00:00Z"));
  }

  @Test
  void municipalityWithoutFilterBuildsItemsFromTheCatalog() {
    List<TerritoryCatalog.Entry> municipalities =
        List.of(
            new TerritoryCatalog.Entry(
                "3301009", "Campos dos Goytacazes", "MUNICIPALITY", "3301009", null, "AVAILABLE"),
            new TerritoryCatalog.Entry(
                "3302403", "Macaé", "MUNICIPALITY", "3302403", null, "AVAILABLE"));
    when(catalog.forGeography(null, null, "MUNICIPALITY"))
        .thenReturn(List.of(municipalities.getFirst()), municipalities);
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(5L, 5L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(List.of(new TerritoryAggregate("3301009", 5L)));

    AnalyticsResponse response =
        service.query(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest(null, null, null, null, null, null, null));

    assertEquals(2, response.items().size());
    assertEquals("3301009", response.items().getFirst().code());
    assertEquals(5L, response.items().getFirst().notificationsTotal());
    assertEquals(0L, response.items().get(1).notificationsTotal());
    verify(catalog, times(2)).forGeography(null, null, "MUNICIPALITY");
  }

  @Test
  void neighborhoodWithDistrictBuildsMappedItems() {
    TerritoryCatalog.Entry neighborhood =
        new TerritoryCatalog.Entry(
            "CG_NH_CENTRO",
            "Centro",
            "NEIGHBORHOOD_OR_LOCALITY",
            "3301009",
            "CG_DIST_SEDE",
            "AVAILABLE");
    when(catalog.forGeography("3301009", "CG_DIST_SEDE", "NEIGHBORHOOD"))
        .thenReturn(List.of(neighborhood));
    when(repository.totals(any(), eq(Geography.NEIGHBORHOOD), any()))
        .thenReturn(new EpidemiologyTotals(3L, 3L));
    when(repository.aggregate(any(), eq(Geography.NEIGHBORHOOD), any()))
        .thenReturn(List.of(new TerritoryAggregate("CG_NH_CENTRO", 3L)));

    AnalyticsResponse response =
        service.query(
            Geography.NEIGHBORHOOD,
            new EpidemiologyFilterRequest(null, null, null, null, null, "3301009", "CG_DIST_SEDE"));

    assertEquals("AVAILABLE", response.coverage().status().name());
    assertEquals(1, response.items().size());
    assertEquals(3L, response.items().getFirst().notificationsTotal());
  }

  @Test
  void sortsTerritoryItemsByCodeBeforeReturningThem() {
    TerritoryCatalog.Entry first =
        new TerritoryCatalog.Entry("B", "Bairro B", "DISTRICT", "3301009", null, "AVAILABLE");
    TerritoryCatalog.Entry second =
        new TerritoryCatalog.Entry("A", "Bairro A", "DISTRICT", "3301009", null, "AVAILABLE");
    when(catalog.forGeography("3301009", null, "DISTRICT")).thenReturn(List.of(first, second));
    when(repository.totals(any(), eq(Geography.DISTRICT), any()))
        .thenReturn(new EpidemiologyTotals(0L, 0L));

    AnalyticsResponse response =
        service.query(
            Geography.DISTRICT,
            new EpidemiologyFilterRequest(null, null, null, null, null, "3301009", null));

    assertEquals(List.of("A", "B"), response.items().stream().map(e -> e.code()).toList());
  }

  @Test
  void districtFilterReturnsOnlyTheRequestedDistrict() {
    TerritoryCatalog.Entry first =
        new TerritoryCatalog.Entry("A", "District A", "DISTRICT", "3301009", null, "AVAILABLE");
    TerritoryCatalog.Entry selected =
        new TerritoryCatalog.Entry("B", "District B", "DISTRICT", "3301009", null, "AVAILABLE");
    when(catalog.forGeography("3301009", "B", "DISTRICT")).thenReturn(List.of(first, selected));
    when(repository.totals(any(), eq(Geography.DISTRICT), any()))
        .thenReturn(new EpidemiologyTotals(4L, 4L));
    when(repository.aggregate(any(), eq(Geography.DISTRICT), eq(List.of("B"))))
        .thenReturn(List.of(new TerritoryAggregate("B", 4L)));

    AnalyticsResponse response =
        service.query(
            Geography.DISTRICT,
            new EpidemiologyFilterRequest(null, null, null, null, null, "3301009", "B"));

    assertEquals(List.of("B"), response.items().stream().map(TerritoryItemResponse::code).toList());
    verify(repository).aggregate(any(), eq(Geography.DISTRICT), eq(List.of("B")));
  }

  @Test
  void municipalityWithCodeUsesTheRequestedMunicipalityOnly() {
    TerritoryCatalog.Entry municipality =
        new TerritoryCatalog.Entry(
            "3302403", "Macaé", "MUNICIPALITY", "3302403", null, "AVAILABLE");
    when(catalog.forGeography("3302403", null, "MUNICIPALITY")).thenReturn(List.of(municipality));
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(2L, 2L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(List.of(new TerritoryAggregate("3302403", 2L)));

    AnalyticsResponse response =
        service.query(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest(null, null, null, null, null, "3302403", null));

    assertEquals(List.of("3302403"), response.items().stream().map(e -> e.code()).toList());
    verify(catalog).forGeography("3302403", null, "MUNICIPALITY");
  }

  @Test
  void municipalityWithUfKeepsOnlyMunicipalitiesFromThatUf() {
    when(catalog.forGeography(null, null, "MUNICIPALITY"))
        .thenReturn(
            List.of(
                new TerritoryCatalog.Entry(
                    "3302403", "Macaé", "MUNICIPALITY", "3302403", null, "AVAILABLE"),
                new TerritoryCatalog.Entry(
                    "3106200", "Belo Horizonte", "MUNICIPALITY", "3106200", null, "AVAILABLE")));
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(1L, 1L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any())).thenReturn(List.of());

    var response =
        service.query(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest(null, null, null, null, null, null, null, "33", null));

    assertEquals(
        List.of("3302403"), response.items().stream().map(TerritoryItemResponse::code).toList());
  }

  @Test
  void regionFilterOnlyReturnsStatesFromTheRequestedRegion() {
    when(repository.totals(any(), any(), any())).thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.aggregate(any(), any(), any())).thenReturn(List.of());

    var response =
        service.query(
            Geography.STATE,
            new EpidemiologyFilterRequest(null, null, null, null, null, null, null, null, "SE"));

    assertFalse(response.items().isEmpty());
    assertTrue(
        response.items().stream()
            .allMatch(
                item ->
                    item.code().equals("31")
                        || item.code().equals("32")
                        || item.code().equals("33")
                        || item.code().equals("35")));
  }

  @Test
  void regionAndStateQueriesExposeNationalAreaItems() {
    when(repository.totals(any(), any(), any())).thenReturn(new EpidemiologyTotals(15L, 15L));
    when(repository.aggregate(any(), any(), any())).thenReturn(List.of());

    var filter = new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, null, null, null, null);
    var regions = service.query(Geography.REGION, filter);
    assertEquals(
        List.of("CO", "N", "NE", "S", "SE"),
        regions.items().stream().map(TerritoryItemResponse::code).sorted().toList());
    Map<String, String> regionNames =
        Map.of("CO", "Centro-Oeste", "N", "Norte", "NE", "Nordeste", "SE", "Sudeste", "S", "Sul");
    for (TerritoryItemResponse item : regions.items()) {
      assertEquals(regionNames.get(item.code()), item.name());
    }

    Map<String, List<String>> statesByRegion =
        Map.of(
            "N", List.of("11", "12", "13", "14", "15", "16", "17"),
            "NE", List.of("21", "22", "23", "24", "25", "26", "27", "28", "29"),
            "SE", List.of("31", "32", "33", "35"),
            "S", List.of("41", "42", "43"),
            "CO", List.of("50", "51", "52", "53"));
    for (String region : statesByRegion.keySet()) {
      var states =
          service.query(
              Geography.STATE,
              new EpidemiologyFilterRequest("DENG", 2026, 1, null, null, null, null, null, region));
      assertEquals(
          statesByRegion.get(region),
          states.items().stream().map(TerritoryItemResponse::code).toList());
    }
  }

  @Test
  void regionQueryWithRegionFilterReturnsOnlyTheSelectedRegion() {
    when(repository.totals(any(), eq(Geography.REGION), any()))
        .thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.aggregate(any(), eq(Geography.REGION), any())).thenReturn(List.of());

    var response =
        service.query(
            Geography.REGION,
            new EpidemiologyFilterRequest(null, null, null, null, null, null, null, null, "SE"));

    assertEquals(
        List.of("SE"), response.items().stream().map(TerritoryItemResponse::code).toList());
  }

  @Test
  void zeroNotificationUnitTotalDoesNotMarkMunicipalityOnlyCoverage() {
    when(catalog.forGeography("3301009", null, "MUNICIPALITY"))
        .thenReturn(
            List.of(
                new TerritoryCatalog.Entry(
                    "3301009", "Campos", "MUNICIPALITY", "3301009", null, "AVAILABLE")));
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.notificationUnitTotals(any())).thenReturn(new EpidemiologyTotals(0L, 0L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any())).thenReturn(List.of());

    var response =
        service.query(
            Geography.MUNICIPALITY,
            new EpidemiologyFilterRequest(null, null, null, null, null, "3301009", null));

    assertNull(response.coverage().territorialLevel());
  }

  @Test
  void includesUnmappedNeighborhoodAggregatesWithKnownPrefixOnly() {
    when(catalog.forGeography("3301009", "D1", "NEIGHBORHOOD"))
        .thenReturn(
            List.of(
                new TerritoryCatalog.Entry(
                    "CNES_BAIRRO:KNOWN", "Known", "NEIGHBORHOOD", "3301009", "D1", "AVAILABLE")));
    when(repository.totals(any(), eq(Geography.NEIGHBORHOOD), any()))
        .thenReturn(new EpidemiologyTotals(5L, 5L));
    when(repository.aggregate(any(), eq(Geography.NEIGHBORHOOD), any()))
        .thenReturn(
            List.of(
                new TerritoryAggregate("CNES_BAIRRO:KNOWN", 3L),
                new TerritoryAggregate("CNES_BAIRRO:UNMAPPED", 2L),
                new TerritoryAggregate("UNRELATED", 7L)));

    var response =
        service.query(
            Geography.NEIGHBORHOOD,
            new EpidemiologyFilterRequest(null, null, null, null, null, "3301009", "D1"));

    assertEquals(
        List.of("CNES_BAIRRO:KNOWN", "CNES_BAIRRO:UNMAPPED"),
        response.items().stream().map(TerritoryItemResponse::code).toList());
  }
}
