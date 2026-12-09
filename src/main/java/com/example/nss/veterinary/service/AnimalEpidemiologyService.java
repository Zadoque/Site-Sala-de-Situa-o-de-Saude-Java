package com.example.nss.veterinary.service;

import com.example.nss.shared.exception.MetadataCatalogUnavailableException;
import com.example.nss.shared.service.CsvCellEncoder;
import com.example.nss.shared.service.PublicationPrecondition;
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
import org.springframework.transaction.support.TransactionOperations;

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
  private final TransactionOperations analyticsSnapshot;

  public AnimalEpidemiologyService(
      AnimalEpidemiologyRepository repository,
      AnimalEpidemiologyMapper mapper,
      AnimalMetadataRepository metadataRepository,
      AnimalHistoricalRepository historicalRepository,
      TransactionOperations analyticsSnapshot) {
    this.repository = repository;
    this.mapper = mapper;
    this.metadataRepository = metadataRepository;
    this.historicalRepository = historicalRepository;
    this.analyticsSnapshot = analyticsSnapshot;
  }

  @PreAuthorize(
      "@animalAnalyticsAuthorization.isPublicOrAllowed(authentication) or @animalAnalyticsAuthorization.isAllowed(authentication)")
  public AnimalEpidemiologyResponse summary(String source, String competence, Integer species) {
    validateSource(source);
    String date = validateFilter(competence, species);
    return analyticsSnapshot.execute(status -> summarySnapshot(source, date, species));
  }

  @PreAuthorize(
      "@animalAnalyticsAuthorization.isPublicOrAllowed(authentication) or @animalAnalyticsAuthorization.isAllowed(authentication)")
  public AnimalMetadataResponse metadata(String source) {
    validateSource(source);
    return analyticsSnapshot.execute(
        status -> {
          AnimalMetadataSnapshot snapshot = publication(source);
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
              metadataRepository.availableMonthsByYear(source),
              List.of(snapshot.geographicLevel() + ":" + snapshot.geographicBasis()));
        });
  }

  @PreAuthorize("@animalAnalyticsAuthorization.isAllowed(authentication)")
  public byte[] export(String source, String competence, Integer species, String ifMatch) {
    validateSource(source);
    String date = validateFilter(competence, species);
    AnimalEpidemiologyResponse response =
        analyticsSnapshot.execute(
            status -> {
              AnimalMetadataSnapshot snapshot = publication(source);
              PublicationPrecondition.check(ifMatch, snapshot.publicationFingerprint());
              return summarySnapshot(snapshot, date, species);
            });
    var coverage = response.coverage();
    StringBuilder csv =
        new StringBuilder(
            "\uFEFFmetric,sourceDataset,publicationFingerprint,geographicLevel,geographicBasis,municipalityIbgeCode,notificationsTotal,coverageStatus,eligibleRecords,mappedRecords,unknownTerritoryRecords,unknownAgeRecords,disclaimer\n");
    String prefix =
        String.join(
                ",",
                response.metric(),
                response.sourceDataset(),
                CsvCellEncoder.encode(response.publicationFingerprint()),
                response.geographicLevel(),
                response.geographicBasis())
            + ",";
    String suffix =
        ","
            + coverage.status()
            + ","
            + coverage.eligibleRecords()
            + ","
            + coverage.mappedRecords()
            + ","
            + coverage.unknownTerritoryRecords()
            + ","
            + coverage.unknownAgeRecords()
            + ","
            + CsvCellEncoder.encode(response.disclaimer())
            + "\n";
    if (response.items().isEmpty()) csv.append(prefix).append(',').append(suffix);
    for (AnimalMapItemResponse item : response.items()) {
      csv.append(prefix)
          .append(CsvCellEncoder.encode(item.municipalityIbgeCode()))
          .append(',')
          .append(item.notificationsTotal())
          .append(suffix);
    }
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private AnimalEpidemiologyResponse summarySnapshot(
      String source, String competence, Integer species) {
    return summarySnapshot(publication(source), competence, species);
  }

  private AnimalEpidemiologyResponse summarySnapshot(
      AnimalMetadataSnapshot publication, String competence, Integer species) {
    return HISTORICAL_SOURCE.equals(publication.sourceDataset())
        ? historicalSummary(publication, competence, species)
        : clinicalSummary(publication, competence, species);
  }

  private AnimalEpidemiologyResponse historicalSummary(
      AnimalMetadataSnapshot publication, String competence, Integer species) {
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

  private AnimalEpidemiologyResponse clinicalSummary(
      AnimalMetadataSnapshot publication, String competence, Integer species) {
    List<AnimalMapItemResponse> items =
        repository.clinicalSummary(competence, species).stream()
            .map(item -> mapper.toItem(item.municipalityIbgeCode(), item.casesTotal()))
            .toList();
    long eligible = repository.clinicalTotal(competence, species);
    long mapped = items.stream().mapToLong(AnimalMapItemResponse::notificationsTotal).sum();
    long unknownAge = repository.clinicalUnknownAgeTotal(competence, species);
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

  private String validateFilter(String competence, Integer species) {
    if (species != null && (species < 0 || species > 2)) {
      throw new IllegalArgumentException("speciesCode inválido");
    }
    if (competence == null || competence.isBlank()) return null;
    String value = competence.trim();
    if (!value.matches("[1-9][0-9]{3}(-(0[1-9]|1[0-2]))?")) {
      throw new IllegalArgumentException("competence deve ser YYYY ou YYYY-MM");
    }
    return value;
  }

  private void validateSource(String source) {
    if (!CLINICAL_SOURCE.equals(source) && !HISTORICAL_SOURCE.equals(source)) {
      throw new IllegalArgumentException("sourceDataset inválido");
    }
  }

  private AnimalMetadataSnapshot publication(String source) {
    return metadataRepository
        .current(source)
        .orElseThrow(
            () ->
                new MetadataCatalogUnavailableException(
                    "Catálogo de metadata animal ausente ou não publicado: " + source));
  }
}
