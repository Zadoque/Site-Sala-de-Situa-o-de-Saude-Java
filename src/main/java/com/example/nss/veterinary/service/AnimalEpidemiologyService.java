package com.example.nss.veterinary.service;

import com.example.nss.shared.exception.MetadataCatalogUnavailableException;
import com.example.nss.shared.service.CsvCellEncoder;
import com.example.nss.veterinary.dto.mapper.AnimalEpidemiologyMapper;
import com.example.nss.veterinary.dto.response.AnimalEpidemiologyResponse;
import com.example.nss.veterinary.dto.response.AnimalMapItemResponse;
import com.example.nss.veterinary.dto.response.AnimalMetadataResponse;
import com.example.nss.veterinary.repository.AnimalEpidemiologyRepository;
import com.example.nss.veterinary.repository.AnimalHistoricalRepository;
import com.example.nss.veterinary.repository.AnimalMetadataRepository;
import com.example.nss.veterinary.repository.AnimalMetadataSnapshot;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class AnimalEpidemiologyService {
  private static final String HISTORICAL_SOURCE = "ESPORO_HISTORICAL_GABRIEL";
  private static final String CLINICAL_SOURCE = "VET_NOTIFICATION_CLINICAL";
  private static final String WEB_SOURCE = "VET_WEB_VERIFIED";
  private static final String BASIS = "NOTIFICATION_MUNICIPALITY";
  private static final String LEVEL = "MUNICIPALITY";

  private final AnimalEpidemiologyRepository repository;
  private final AnimalEpidemiologyMapper mapper;
  private final AnimalMetadataRepository metadataRepository;
  private final AnimalHistoricalRepository historicalRepository;

  public AnimalEpidemiologyService(
      AnimalEpidemiologyRepository repository,
      AnimalEpidemiologyMapper mapper,
      AnimalMetadataRepository metadataRepository,
      AnimalHistoricalRepository historicalRepository) {
    this.repository = repository;
    this.mapper = mapper;
    this.metadataRepository = metadataRepository;
    this.historicalRepository = historicalRepository;
  }

  @PreAuthorize("@animalAnalyticsAuthorization.isAllowed(authentication)")
  public AnimalEpidemiologyResponse summary(String source, String competence, Integer species) {
    validateSource(source);
    String date = normalize(competence);
    if (HISTORICAL_SOURCE.equals(source)) return historicalSummary(date, species);
    if (CLINICAL_SOURCE.equals(source)) return clinicalSummary(date, species);

    List<AnimalMapItemResponse> items =
        repository.liveSummary(date, species).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    long eligible = repository.liveTotal(date, species);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    return mapper.toResponse(
        "notifications",
        "ESPORO",
        source,
        "VET_WEB_VERIFIED_LIVE",
        null,
        "VET_NOTIFICATION_TERRITORY_V1",
        BASIS,
        LEVEL,
        items,
        mapper.toCoverage(
            eligible == mapped ? "AVAILABLE" : "PARTIAL", eligible, mapped, eligible - mapped),
        "Notificações não equivalem a casos confirmados.");
  }

  @PreAuthorize("@animalAnalyticsAuthorization.isAllowed(authentication)")
  public AnimalMetadataResponse metadata(String source) {
    validateSource(source);
    if (HISTORICAL_SOURCE.equals(source)) return historicalMetadata();
    if (CLINICAL_SOURCE.equals(source)) return clinicalMetadata();
    return mapper.toMetadata(
        source,
        "VET_WEB_VERIFIED_LIVE",
        mapper.toCoverage("UNAVAILABLE", 0, 0, 0),
        List.of(),
        List.of());
  }

  private AnimalMetadataResponse clinicalMetadata() {
    AnimalMetadataSnapshot snapshot = clinicalPublication();
    return mapper.toMetadata(
        snapshot.sourceDataset(),
        snapshot.publicationFingerprint(),
        mapper.toCoverage(
            snapshot.totalCases() == 0
                ? "UNAVAILABLE"
                : snapshot.totalCases() == snapshot.mappedCases() ? "AVAILABLE" : "PARTIAL",
            snapshot.totalCases(),
            snapshot.mappedCases(),
            snapshot.unknownTerritoryCases(),
            snapshot.unknownAgeCases(),
            snapshot.unavailableDimensions()),
        snapshot.availableYears(),
        List.of(snapshot.geographicLevel() + ":" + snapshot.geographicBasis()));
  }

  @PreAuthorize("@animalAnalyticsAuthorization.isAllowed(authentication)")
  public byte[] export(String source, String competence) {
    validateSource(source);
    String date = normalize(competence);
    if (HISTORICAL_SOURCE.equals(source)) return historicalExport(date);
    if (CLINICAL_SOURCE.equals(source)) return clinicalExport(date);

    List<AnimalMapItemResponse> items =
        repository.liveExport(date).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,notificationsTotal,disclaimer\n");
    for (AnimalMapItemResponse item : items)
      csv.append("notifications,VET_WEB_VERIFIED,VET_WEB_VERIFIED_LIVE,")
          .append(CsvCellEncoder.encode(item.municipalityIbgeCode()))
          .append(',')
          .append(item.notificationsTotal())
          .append(",Notificações não equivalem a casos confirmados.\n");
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private AnimalEpidemiologyResponse historicalSummary(String competence, Integer species) {
    AnimalMetadataSnapshot publication = historicalPublication();
    List<AnimalMapItemResponse> items =
        historicalRepository.summary(competence, species).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    long eligible = historicalRepository.total(competence, species);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    return mapper.toResponse(
        "notifications",
        "ESPORO",
        publication.sourceDataset(),
        publication.publicationFingerprint(),
        publication.publishedAt(),
        "1.6",
        publication.geographicBasis(),
        publication.geographicLevel(),
        items,
        mapper.toCoverage(
            eligible == 0 ? "NO_DATA" : eligible == mapped ? "AVAILABLE" : "PARTIAL",
            eligible,
            mapped,
            publication.unknownTerritoryCases(),
            publication.unknownAgeCases(),
            publication.unavailableDimensions()),
        "Apenas município de notificação; notificações não equivalem a casos confirmados.");
  }

  private AnimalMetadataResponse historicalMetadata() {
    AnimalMetadataSnapshot snapshot = historicalPublication();
    return mapper.toMetadata(
        snapshot.sourceDataset(),
        snapshot.publicationFingerprint(),
        mapper.toCoverage(
            snapshot.totalCases() == 0
                ? "NO_DATA"
                : snapshot.totalCases() == snapshot.mappedCases() ? "AVAILABLE" : "PARTIAL",
            snapshot.totalCases(),
            snapshot.mappedCases(),
            snapshot.unknownTerritoryCases(),
            snapshot.unknownAgeCases(),
            snapshot.unavailableDimensions()),
        snapshot.availableYears(),
        List.of(snapshot.geographicLevel() + ":" + snapshot.geographicBasis()));
  }

  private byte[] historicalExport(String competence) {
    AnimalMetadataSnapshot publication = historicalPublication();
    List<AnimalMapItemResponse> items =
        historicalRepository.summary(competence, null).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,geographicLevel,geographicBasis,municipalityIbgeCode,notificationsTotal,coverageStatus,eligibleRecords,mappedRecords,unknownTerritoryRecords,unknownAgeRecords,disclaimer\n");
    for (AnimalMapItemResponse item : items)
      csv.append("notifications,")
          .append(publication.sourceDataset())
          .append(',')
          .append(CsvCellEncoder.encode(publication.publicationFingerprint()))
          .append(",MUNICIPALITY,NOTIFICATION_MUNICIPALITY,")
          .append(CsvCellEncoder.encode(item.municipalityIbgeCode()))
          .append(',')
          .append(item.notificationsTotal())
          .append(',')
          .append(publication.totalCases() == publication.mappedCases() ? "AVAILABLE" : "PARTIAL")
          .append(',')
          .append(publication.totalCases())
          .append(',')
          .append(publication.mappedCases())
          .append(',')
          .append(publication.unknownTerritoryCases())
          .append(',')
          .append(publication.unknownAgeCases())
          .append(
              ",Apenas município de notificação; notificações não equivalem a casos confirmados.\n");
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private AnimalEpidemiologyResponse clinicalSummary(String competence, Integer species) {
    List<AnimalMapItemResponse> items =
        repository.clinicalSummary(competence, species).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    long eligible = repository.clinicalTotal(competence, species);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    AnimalMetadataSnapshot publication = clinicalPublication();
    return mapper.toResponse(
        "notifications",
        "ESPORO",
        CLINICAL_SOURCE,
        publication.publicationFingerprint(),
        publication.publishedAt(),
        "VET_NOTIFICATION_CLINICAL_V1",
        BASIS,
        LEVEL,
        items,
        mapper.toCoverage(
            eligible == mapped ? "AVAILABLE" : "PARTIAL",
            eligible,
            mapped,
            publication.unknownTerritoryCases(),
            publication.unknownAgeCases(),
            publication.unavailableDimensions()),
        "Notificações clínicas validadas; não equivalem a casos confirmados.");
  }

  private byte[] clinicalExport(String competence) {
    List<AnimalMapItemResponse> items =
        repository.clinicalExport(competence).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    String fingerprint = clinicalPublication().publicationFingerprint();
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,notificationsTotal,disclaimer\n");
    for (AnimalMapItemResponse item : items)
      csv.append("notifications,VET_NOTIFICATION_CLINICAL,")
          .append(CsvCellEncoder.encode(fingerprint))
          .append(',')
          .append(CsvCellEncoder.encode(item.municipalityIbgeCode()))
          .append(',')
          .append(item.notificationsTotal())
          .append(",Notificações clínicas validadas; não equivalem a casos confirmados.\n");
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private String normalize(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private void validateSource(String source) {
    if (!WEB_SOURCE.equals(source)
        && !CLINICAL_SOURCE.equals(source)
        && !HISTORICAL_SOURCE.equals(source)) {
      throw new IllegalArgumentException("sourceDataset inválido");
    }
  }

  private AnimalMetadataSnapshot historicalPublication() {
    return metadataRepository
        .current(HISTORICAL_SOURCE)
        .orElseThrow(
            () ->
                new MetadataCatalogUnavailableException(
                    "Catálogo de metadata animal histórica ausente ou não publicado"));
  }

  private AnimalMetadataSnapshot clinicalPublication() {
    return metadataRepository
        .current(CLINICAL_SOURCE)
        .orElseThrow(
            () ->
                new MetadataCatalogUnavailableException(
                    "Catálogo de metadata animal clínica ausente ou não publicado"));
  }
}
