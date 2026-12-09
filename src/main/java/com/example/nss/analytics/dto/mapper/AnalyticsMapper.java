package com.example.nss.analytics.dto.mapper;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.dto.response.AnalyticsResponse;
import com.example.nss.analytics.dto.response.CoverageResponse;
import com.example.nss.analytics.dto.response.FilterResponse;
import com.example.nss.analytics.dto.response.TerritoryItemResponse;
import com.example.nss.analytics.entity.CoverageStatus;
import com.example.nss.analytics.entity.Geography;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValueMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AnalyticsMapper {
  default Geography toGeography(String value) {
    try {
      return Geography.valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("geography inválida", e);
    }
  }

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "notificationsTotal", source = "total")
  TerritoryItemResponse toTerritoryItem(
      String code, String name, Long total, String parentDistrictId);

  FilterResponse toFilterResponse(EpidemiologyFilterRequest filter);

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  @Mapping(target = "mappedNotificationsTotal", source = "mapped")
  @Mapping(target = "unmappedNotificationsTotal", source = "unmapped")
  CoverageResponse toCoverage(
      CoverageStatus status, long mapped, long unmapped, String territorialLevel, String reason);

  default TerritoryItemResponse toUnmappedNeighborhood(
      String code, Long total, String parentDistrictId) {
    String[] parts = code.split(":", 3);
    String name =
        parts.length < 3 || parts[2].isBlank()
            ? "Bairro informado no CNES"
            : URLDecoder.decode(parts[2], StandardCharsets.UTF_8);
    return toTerritoryItem(code, name, total, parentDistrictId);
  }

  default AnalyticsResponse toAnalyticsResponse(
      Geography geography,
      EpidemiologyFilterRequest filter,
      Long total,
      CoverageStatus status,
      long mapped,
      long unmapped,
      String territorialLevel,
      String reason,
      List<TerritoryItemResponse> items,
      Instant sourceExtractedAt,
      Instant addedAt,
      String publicationFingerprint) {
    return new AnalyticsResponse(
        "notifications",
        geography,
        toFilterResponse(java.util.Objects.requireNonNull(filter)),
        total,
        toCoverage(status, mapped, unmapped, territorialLevel, reason),
        items,
        sourceExtractedAt,
        addedAt,
        publicationFingerprint);
  }
}
