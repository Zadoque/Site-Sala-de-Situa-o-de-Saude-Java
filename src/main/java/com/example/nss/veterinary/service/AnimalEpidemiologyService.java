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
  private static final String CLINICAL_SOURCE = "VET_WEB_VERIFIED";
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
    return clinicalSummary(date, species);
  }

  @PreAuthorize("@animalAnalyticsAuthorization.isAllowed(authentication)")
  public AnimalMetadataResponse metadata(String source) {
    validateSource(source);
    if (HISTORICAL_SOURCE.equals(source)) return historicalMetadata();
    return clinicalMetadata();
  }

  private AnimalMetadataResponse clinicalMetadata() {
    AnimalMetadataSnapshot snapshot = clinicalPublication();
    return mapper.toMetadata(
        snapshot.sourceDataset(),
        snapshot.publicationFingerprint(),
        snapshot.publishedAt(),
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

  @PreAuthorize("@animalAnalyticsAuthorization.isAllowed(authentication)")
  public byte[] export(String source, String competence) {
    validateSource(source);
    String date = normalize(competence);
    if (HISTORICAL_SOURCE.equals(source)) return historicalExport(date);
    return clinicalExport(date);
  }

  private AnimalEpidemiologyResponse historicalSummary(String competence, Integer species) {
    AnimalMetadataSnapshot publication = historicalPublication();
    List<AnimalMapItemResponse> items =
        historicalRepository.summary(competence, species).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    long eligible = historicalRepository.total(competence, species);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    long unknownAge = historicalRepository.unknownAgeTotal(competence, species);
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
            eligible - mapped,
            unknownAge,
            publication.unavailableDimensions()),
        "Apenas município de notificação; notificações não equivalem a casos confirmados.");
  }

  private AnimalMetadataResponse historicalMetadata() {
    AnimalMetadataSnapshot snapshot = historicalPublication();
    return mapper.toMetadata(
        snapshot.sourceDataset(),
        snapshot.publicationFingerprint(),
        snapshot.publishedAt(),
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
    long eligible = historicalRepository.total(competence, null);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    long unknownAge = historicalRepository.unknownAgeTotal(competence, null);
    String coverageStatus =
        eligible == 0 ? "NO_DATA" : eligible == mapped ? "AVAILABLE" : "PARTIAL";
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
          .append(coverageStatus)
          .append(',')
          .append(eligible)
          .append(',')
          .append(mapped)
          .append(',')
          .append(eligible - mapped)
          .append(',')
          .append(unknownAge)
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
    long unknownAge = repository.clinicalUnknownAgeTotal(competence, species);
    AnimalMetadataSnapshot publication = clinicalPublication();
    return mapper.toResponse(
        "notifications",
        "ESPORO",
        CLINICAL_SOURCE,
        publication.publicationFingerprint(),
        publication.publishedAt(),
        "VET_WEB_VERIFIED_V1",
        BASIS,
        LEVEL,
        items,
        mapper.toCoverage(
            eligible == 0 ? "NO_DATA" : eligible == mapped ? "AVAILABLE" : "PARTIAL",
            eligible,
            mapped,
            eligible - mapped,
            unknownAge,
            publication.unavailableDimensions()),
        "Notificações clínicas validadas; não equivalem a casos confirmados.");
  }

  private byte[] clinicalExport(String competence) {
    List<AnimalMapItemResponse> items =
        repository.clinicalExport(competence).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    AnimalMetadataSnapshot publication = clinicalPublication();
    long eligible = repository.clinicalTotal(competence, null);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    long unknownAge = repository.clinicalUnknownAgeTotal(competence, null);
    String coverageStatus =
        eligible == 0 ? "NO_DATA" : eligible == mapped ? "AVAILABLE" : "PARTIAL";
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,territoryCode,notificationsTotal,coverageStatus,eligibleRecords,mappedRecords,unknownTerritoryRecords,unknownAgeRecords,disclaimer\n");
    for (AnimalMapItemResponse item : items)
      csv.append("notifications,VET_WEB_VERIFIED,")
          .append(CsvCellEncoder.encode(publication.publicationFingerprint()))
          .append(',')
          .append(CsvCellEncoder.encode(item.municipalityIbgeCode()))
          .append(',')
          .append(item.notificationsTotal())
          .append(',')
          .append(coverageStatus)
          .append(',')
          .append(eligible)
          .append(',')
          .append(mapped)
          .append(',')
          .append(eligible - mapped)
          .append(',')
          .append(unknownAge)
          .append(",Notificações clínicas validadas; não equivalem a casos confirmados.\n");
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private String normalize(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private void validateSource(String source) {
    if (!CLINICAL_SOURCE.equals(source) && !HISTORICAL_SOURCE.equals(source)) {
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
