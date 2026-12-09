package com.example.nss.veterinary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.shared.exception.MetadataCatalogUnavailableException;
import com.example.nss.veterinary.dto.mapper.AnimalEpidemiologyMapper;
import com.example.nss.veterinary.repository.AnimalEpidemiologyRepository;
import com.example.nss.veterinary.repository.AnimalHistoricalAggregate;
import com.example.nss.veterinary.repository.AnimalHistoricalRepository;
import com.example.nss.veterinary.repository.AnimalMapAggregate;
import com.example.nss.veterinary.repository.AnimalMetadataRepository;
import com.example.nss.veterinary.repository.AnimalMetadataSnapshot;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.transaction.support.TransactionOperations;

class AnimalEpidemiologyServiceTest {
  private static final AnimalEpidemiologyMapper MAPPER =
      Mappers.getMapper(AnimalEpidemiologyMapper.class);

  @Test
  void verifiedSummaryReadsPublishedGoldAndReportsPartialCoverage() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    when(repository.clinicalSummary("2026-10", null))
        .thenReturn(List.of(new AnimalMapAggregate("1234567", 2)));
    when(repository.clinicalTotal("2026-10", null)).thenReturn(3L);
    when(repository.clinicalUnknownAgeTotal("2026-10", null)).thenReturn(1L);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(3, 2)));
    var response =
        new AnimalEpidemiologyService(
                repository,
                MAPPER,
                metadata,
                mock(AnimalHistoricalRepository.class),
                TransactionOperations.withoutTransaction())
            .summary("VET_WEB_VERIFIED", " 2026-10 ", null);

    assertEquals("PARTIAL", response.coverage().status());
    assertEquals(1, response.coverage().unknownTerritoryRecords());
    assertEquals(1, response.coverage().unknownAgeRecords());
    assertEquals("1234567", response.items().getFirst().municipalityIbgeCode());
  }

  @Test
  void verifiedExportEscapesSpreadsheetFormulas() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    when(repository.clinicalSummary(null, null))
        .thenReturn(List.of(new AnimalMapAggregate("=1+1", 2)));
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(2, 2)));
    var csv =
        new String(
            new AnimalEpidemiologyService(
                    repository,
                    MAPPER,
                    metadata,
                    mock(AnimalHistoricalRepository.class),
                    TransactionOperations.withoutTransaction())
                .export("VET_WEB_VERIFIED", " ", null, "fingerprint"),
            StandardCharsets.UTF_8);

    assertTrue(csv.startsWith("\uFEFF"));
    assertTrue(csv.contains(",'=1+1,2,"));
  }

  @Test
  void clinicalMetadataReportsPublishedCoverage() {
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(5, 4)));
    when(metadata.availableMonthsByYear("VET_WEB_VERIFIED"))
        .thenReturn(Map.of("2026", List.of(10, 11)));
    var response =
        new AnimalEpidemiologyService(
                mock(AnimalEpidemiologyRepository.class),
                MAPPER,
                metadata,
                mock(AnimalHistoricalRepository.class),
                TransactionOperations.withoutTransaction())
            .metadata("VET_WEB_VERIFIED");

    assertEquals("fingerprint", response.publicationFingerprint());
    assertEquals("PARTIAL", response.coverage().status());
    assertEquals(1, response.coverage().unknownTerritoryRecords());
    assertEquals(Map.of("2026", List.of(10, 11)), response.availableMonthsByYear());
  }

  @Test
  void clinicalMetadataFailsWhenNoPublicationIsAvailable() {
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.empty());

    var error =
        assertThrows(
            MetadataCatalogUnavailableException.class,
            () ->
                new AnimalEpidemiologyService(
                        mock(AnimalEpidemiologyRepository.class),
                        MAPPER,
                        metadata,
                        mock(AnimalHistoricalRepository.class),
                        TransactionOperations.withoutTransaction())
                    .metadata("VET_WEB_VERIFIED"));

    assertEquals(
        "Catálogo de metadata animal ausente ou não publicado: VET_WEB_VERIFIED",
        error.getMessage());
  }

  @Test
  void clinicalSummaryUsesPublishedMetadataAndMappedRows() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    when(repository.clinicalSummary(null, 2))
        .thenReturn(List.of(new AnimalMapAggregate("1234567", 2)));
    when(repository.clinicalTotal(null, 2)).thenReturn(2L);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(2, 2)));
    var response =
        new AnimalEpidemiologyService(
                repository,
                MAPPER,
                metadata,
                mock(AnimalHistoricalRepository.class),
                TransactionOperations.withoutTransaction())
            .summary("VET_WEB_VERIFIED", null, 2);

    assertEquals("AVAILABLE", response.coverage().status());
    assertEquals("fingerprint", response.publicationFingerprint());
    assertEquals("VET_WEB_VERIFIED", response.sourceDataset());
  }

  @Test
  void verifiedSummaryReportsAvailableWhenAllEligibleRecordsMap() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    when(repository.clinicalSummary(null, null))
        .thenReturn(List.of(new AnimalMapAggregate("1234567", 2)));
    when(repository.clinicalTotal(null, null)).thenReturn(2L);
    when(repository.clinicalUnknownAgeTotal(null, null)).thenReturn(1L);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(2, 2)));

    var response =
        new AnimalEpidemiologyService(
                repository,
                MAPPER,
                metadata,
                mock(AnimalHistoricalRepository.class),
                TransactionOperations.withoutTransaction())
            .summary("VET_WEB_VERIFIED", null, null);

    assertEquals("AVAILABLE", response.coverage().status());
    assertEquals(0, response.coverage().unknownTerritoryRecords());
    assertEquals(1, response.coverage().unknownAgeRecords());
  }

  @Test
  void metadataDistinguishesUnavailablePartialAndAvailablePublications() {
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED"))
        .thenReturn(Optional.of(clinicalSnapshot(0, 0)), Optional.of(clinicalSnapshot(5, 5)));
    when(metadata.current("ESPORO_HISTORICAL_GABRIEL"))
        .thenReturn(
            Optional.of(snapshot(0, 0)), Optional.of(snapshot(4, 3)), Optional.of(snapshot(4, 4)));
    when(metadata.availableMonthsByYear("VET_WEB_VERIFIED")).thenReturn(Map.of());
    when(metadata.availableMonthsByYear("ESPORO_HISTORICAL_GABRIEL")).thenReturn(Map.of());
    var service =
        new AnimalEpidemiologyService(
            mock(AnimalEpidemiologyRepository.class),
            MAPPER,
            metadata,
            mock(AnimalHistoricalRepository.class),
            TransactionOperations.withoutTransaction());

    assertEquals("NO_DATA", service.metadata("VET_WEB_VERIFIED").coverage().status());
    assertEquals("AVAILABLE", service.metadata("VET_WEB_VERIFIED").coverage().status());
    assertEquals("NO_DATA", service.metadata("ESPORO_HISTORICAL_GABRIEL").coverage().status());
    assertEquals("PARTIAL", service.metadata("ESPORO_HISTORICAL_GABRIEL").coverage().status());
    assertEquals("AVAILABLE", service.metadata("ESPORO_HISTORICAL_GABRIEL").coverage().status());
  }

  @Test
  void historicalSummaryDistinguishesAvailableFromPartialTerritorialCoverage() {
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("ESPORO_HISTORICAL_GABRIEL")).thenReturn(Optional.of(snapshot(2, 1)));
    var historical = mock(AnimalHistoricalRepository.class);
    when(historical.summary(null, null))
        .thenReturn(List.of(new AnimalHistoricalAggregate("1234567", 1)));
    when(historical.total(null, null)).thenReturn(1L, 2L);
    var service =
        new AnimalEpidemiologyService(
            mock(AnimalEpidemiologyRepository.class),
            MAPPER,
            metadata,
            historical,
            TransactionOperations.withoutTransaction());

    assertEquals(
        "AVAILABLE", service.summary("ESPORO_HISTORICAL_GABRIEL", null, null).coverage().status());
    assertEquals(
        "PARTIAL", service.summary("ESPORO_HISTORICAL_GABRIEL", null, null).coverage().status());
  }

  @Test
  void clinicalSummaryReportsPartialCoverageWhenEligibleRowsAreUnmapped() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    when(repository.clinicalSummary(null, null))
        .thenReturn(List.of(new AnimalMapAggregate("1234567", 1)));
    when(repository.clinicalTotal(null, null)).thenReturn(2L);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(2, 2)));

    var response =
        new AnimalEpidemiologyService(
                repository,
                MAPPER,
                metadata,
                mock(AnimalHistoricalRepository.class),
                TransactionOperations.withoutTransaction())
            .summary("VET_WEB_VERIFIED", null, null);

    assertEquals("PARTIAL", response.coverage().status());
  }

  @Test
  void invalidSourceIsRejectedByEveryPublicOperation() {
    var service =
        new AnimalEpidemiologyService(
            mock(AnimalEpidemiologyRepository.class),
            MAPPER,
            mock(AnimalMetadataRepository.class),
            mock(AnimalHistoricalRepository.class),
            TransactionOperations.withoutTransaction());

    assertThrows(IllegalArgumentException.class, () -> service.summary("bad", null, null));
    assertThrows(IllegalArgumentException.class, () -> service.metadata("bad"));
    assertThrows(
        IllegalArgumentException.class, () -> service.export("bad", null, null, "fingerprint"));
  }

  @Test
  void historicalSummaryIsMunicipalOnlyAndDoesNotQueryLiveVetData() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("ESPORO_HISTORICAL_GABRIEL")).thenReturn(Optional.of(snapshot()));
    var historical = mock(AnimalHistoricalRepository.class);
    when(historical.summary(null, null)).thenReturn(List.of());
    when(historical.total(null, null)).thenReturn(0L);
    var response =
        new AnimalEpidemiologyService(
                repository,
                MAPPER,
                metadata,
                historical,
                TransactionOperations.withoutTransaction())
            .summary("ESPORO_HISTORICAL_GABRIEL", null, null);

    assertEquals("NOTIFICATION_MUNICIPALITY", response.geographicBasis());
    assertEquals("NO_DATA", response.coverage().status());
    assertEquals(0, response.items().size());
    verifyNoInteractions(repository);
  }

  @Test
  void historicalExportIsRejectedInsteadOfProducingAnUntraceableFile() {
    var repository = mock(AnimalEpidemiologyRepository.class);

    var error =
        assertThrows(
            MetadataCatalogUnavailableException.class,
            () ->
                new AnimalEpidemiologyService(
                        repository,
                        MAPPER,
                        mock(AnimalMetadataRepository.class),
                        mock(AnimalHistoricalRepository.class),
                        TransactionOperations.withoutTransaction())
                    .export("ESPORO_HISTORICAL_GABRIEL", null, null, "fingerprint"));

    assertEquals(
        "Catálogo de metadata animal ausente ou não publicado: ESPORO_HISTORICAL_GABRIEL",
        error.getMessage());
    verifyNoInteractions(repository);
  }

  @Test
  void historicalExportIncludesPublicationCoverageAndEscapesFormulaFields() {
    var historical = mock(AnimalHistoricalRepository.class);
    when(historical.summary("2020", null))
        .thenReturn(List.of(new AnimalHistoricalAggregate("=1+1", 2)));
    when(historical.total("2020", null)).thenReturn(2L);
    when(historical.unknownAgeTotal("2020", null)).thenReturn(1L);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("ESPORO_HISTORICAL_GABRIEL")).thenReturn(Optional.of(snapshot(258, 258)));

    var csv =
        new String(
            new AnimalEpidemiologyService(
                    mock(AnimalEpidemiologyRepository.class),
                    MAPPER,
                    metadata,
                    historical,
                    TransactionOperations.withoutTransaction())
                .export("ESPORO_HISTORICAL_GABRIEL", "2020", null, "fingerprint"),
            StandardCharsets.UTF_8);

    assertTrue(csv.startsWith("\uFEFFmetric,sourceDataset"));
    assertTrue(
        csv.contains(
            ",fingerprint,MUNICIPALITY,NOTIFICATION_MUNICIPALITY,'=1+1,2,AVAILABLE,2,2,0,1,"));
  }

  @Test
  void clinicalExportUsesPublishedFingerprintAndEscapesSpreadsheetFormulas() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    when(repository.clinicalSummary(null, null))
        .thenReturn(List.of(new AnimalMapAggregate("=1+1", 2)));
    when(repository.clinicalTotal(null, null)).thenReturn(2L);
    when(repository.clinicalUnknownAgeTotal(null, null)).thenReturn(1L);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED"))
        .thenReturn(
            Optional.of(
                new AnimalMetadataSnapshot(
                    "VET_WEB_VERIFIED",
                    "=fingerprint",
                    "MUNICIPALITY",
                    "NOTIFICATION_MUNICIPALITY",
                    2,
                    2,
                    0,
                    0,
                    List.of(),
                    List.of(),
                    OffsetDateTime.parse("2026-11-20T00:00:00Z"))));

    var csv =
        new String(
            new AnimalEpidemiologyService(
                    repository,
                    MAPPER,
                    metadata,
                    mock(AnimalHistoricalRepository.class),
                    TransactionOperations.withoutTransaction())
                .export("VET_WEB_VERIFIED", null, null, "=fingerprint"),
            StandardCharsets.UTF_8);

    assertTrue(csv.startsWith("\uFEFFmetric,sourceDataset"));
    assertTrue(csv.contains("coverageStatus,eligibleRecords,mappedRecords"));
    assertTrue(
        csv.contains(
            "VET_WEB_VERIFIED,'=fingerprint,MUNICIPALITY,NOTIFICATION_MUNICIPALITY,'=1+1,2,AVAILABLE,2,2,0,1,"));
  }

  @Test
  void exportReusesTheSelectedSpeciesAndPreservesUnmappedTotalsWithoutTerritoryRows() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(4, 1)));
    when(repository.clinicalTotal("2026-10", 0)).thenReturn(3L);
    when(repository.clinicalUnknownAgeTotal("2026-10", 0)).thenReturn(2L);
    var service =
        new AnimalEpidemiologyService(
            repository,
            MAPPER,
            metadata,
            mock(AnimalHistoricalRepository.class),
            TransactionOperations.withoutTransaction());

    var summary = service.summary("VET_WEB_VERIFIED", "2026-10", 0);
    var csv =
        new String(
            service.export("VET_WEB_VERIFIED", "2026-10", 0, summary.publicationFingerprint()),
            StandardCharsets.UTF_8);

    assertEquals(3, summary.coverage().eligibleRecords());
    assertTrue(csv.contains(",NOTIFICATION_MUNICIPALITY,,,PARTIAL,3,0,3,2,"));
  }

  @Test
  void exportRejectsStalePublicationBeforeQueryingFacts() {
    var repository = mock(AnimalEpidemiologyRepository.class);
    var metadata = mock(AnimalMetadataRepository.class);
    when(metadata.current("VET_WEB_VERIFIED")).thenReturn(Optional.of(clinicalSnapshot(4, 1)));
    var service =
        new AnimalEpidemiologyService(
            repository,
            MAPPER,
            metadata,
            mock(AnimalHistoricalRepository.class),
            TransactionOperations.withoutTransaction());

    var error =
        assertThrows(
            com.example.nss.shared.exception.ServiceFailure.class,
            () -> service.export("VET_WEB_VERIFIED", "2026", 2, "old"));
    assertEquals(com.example.nss.shared.exception.ServiceFailure.Kind.STATE_CONFLICT, error.kind());
    verifyNoInteractions(repository);
  }

  private AnimalMetadataSnapshot snapshot() {
    return snapshot(0, 0);
  }

  private AnimalMetadataSnapshot snapshot(long total, long mapped) {
    return snapshot("ESPORO_HISTORICAL_GABRIEL", total, mapped);
  }

  private AnimalMetadataSnapshot clinicalSnapshot(long total, long mapped) {
    return snapshot("VET_WEB_VERIFIED", total, mapped);
  }

  private AnimalMetadataSnapshot snapshot(String source, long total, long mapped) {
    return new AnimalMetadataSnapshot(
        source,
        "fingerprint",
        "MUNICIPALITY",
        "NOTIFICATION_MUNICIPALITY",
        total,
        mapped,
        total - mapped,
        0,
        List.of(),
        List.of(),
        OffsetDateTime.parse("2026-11-20T00:00:00Z"));
  }
}
