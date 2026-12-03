package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.AnimalCoverageResponse;
import com.example.nss.veterinary.dto.response.AnimalEpidemiologyResponse;
import com.example.nss.veterinary.dto.response.AnimalMapItemResponse;
import com.example.nss.veterinary.dto.response.AnimalMetadataResponse;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AnimalEpidemiologyMapper {
  public AnimalMapItemResponse toItem(String territoryCode, long notificationsTotal) {
    return new AnimalMapItemResponse(territoryCode, notificationsTotal);
  }

  public AnimalCoverageResponse toCoverage(
      String status, long eligible, long mapped, long unknown) {
    return new AnimalCoverageResponse(
        status, eligible, mapped, unknown, 0, List.of("NEIGHBORHOOD", "DISTRICT"));
  }

  public AnimalCoverageResponse toCoverage(
      String status,
      long eligible,
      long mapped,
      long unknown,
      long unknownAge,
      List<String> unavailableDimensions) {
    return new AnimalCoverageResponse(
        status, eligible, mapped, unknown, unknownAge, unavailableDimensions);
  }

  public AnimalEpidemiologyResponse toResponse(
      String metric,
      String disease,
      String sourceDataset,
      String fingerprint,
      OffsetDateTime publishedAt,
      String definitionVersion,
      String basis,
      String geographicLevel,
      List<AnimalMapItemResponse> items,
      AnimalCoverageResponse coverage,
      String disclaimer) {
    return new AnimalEpidemiologyResponse(
        metric,
        disease,
        sourceDataset,
        fingerprint,
        publishedAt,
        definitionVersion,
        basis,
        geographicLevel,
        items,
        coverage,
        disclaimer);
  }

  public AnimalMetadataResponse toMetadata(
      String source,
      String fingerprint,
      OffsetDateTime publishedAt,
      AnimalCoverageResponse coverage,
      List<Integer> years,
      List<String> municipalityOnlyScopes) {
    return new AnimalMetadataResponse(
        source, fingerprint, publishedAt, coverage, years, municipalityOnlyScopes);
  }
}
