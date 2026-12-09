package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.AnimalCoverageResponse;
import com.example.nss.veterinary.dto.response.AnimalEpidemiologyResponse;
import com.example.nss.veterinary.dto.response.AnimalMapItemResponse;
import com.example.nss.veterinary.dto.response.AnimalMetadataResponse;
import java.time.OffsetDateTime;
import java.util.List;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValueMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AnimalEpidemiologyMapper {
  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "municipalityIbgeCode", source = "territoryCode")
  AnimalMapItemResponse toItem(String territoryCode, long notificationsTotal);

  default AnimalCoverageResponse toCoverage(
      String status, long eligible, long mapped, long unknown) {
    return toCoverage(status, eligible, mapped, unknown, 0, List.of("NEIGHBORHOOD", "DISTRICT"));
  }

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "eligibleRecords", source = "eligible")
  @Mapping(target = "mappedRecords", source = "mapped")
  @Mapping(target = "unknownTerritoryRecords", source = "unknown")
  @Mapping(target = "unknownAgeRecords", source = "unknownAge")
  @Mapping(target = "unavailableDimensions", expression = "java(unavailableDimensions)")
  AnimalCoverageResponse toCoverage(
      String status,
      long eligible,
      long mapped,
      long unknown,
      long unknownAge,
      List<String> unavailableDimensions);

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "publicationFingerprint", source = "fingerprint")
  @Mapping(target = "geographicBasis", source = "basis")
  @Mapping(target = "items", expression = "java(items)")
  @Mapping(target = "coverage", source = "coverage")
  AnimalEpidemiologyResponse toResponse(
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
      String disclaimer);

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "sourceDataset", source = "source")
  @Mapping(target = "publicationFingerprint", source = "fingerprint")
  @Mapping(target = "coverage", source = "coverage")
  @Mapping(target = "availableYears", expression = "java(years)")
  @Mapping(target = "availableMonthsByYear", expression = "java(availableMonthsByYear)")
  @Mapping(target = "municipalityOnlyScopes", expression = "java(municipalityOnlyScopes)")
  AnimalMetadataResponse toMetadata(
      String source,
      String fingerprint,
      OffsetDateTime publishedAt,
      AnimalCoverageResponse coverage,
      List<Integer> years,
      java.util.Map<String, List<Integer>> availableMonthsByYear,
      List<String> municipalityOnlyScopes);
}
