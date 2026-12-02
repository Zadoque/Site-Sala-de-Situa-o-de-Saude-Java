package com.example.nss.analytics.dto.mapper;

import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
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
import org.springframework.stereotype.Component;

@Component
public class AnalyticsMapper {
  public EpidemiologyFilterRequest toFilterRequest(EpidemiologyExportRequest request) {
    return new EpidemiologyFilterRequest(
        request.disease(), request.year(), request.month(), null, null, null, null);
  }

  public Geography toGeography(String value) {
    try {
      return Geography.valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("geography inválida", e);
    }
  }

  public TerritoryItemResponse toTerritoryItem(
      String code, String name, Long total, String parentDistrictId) {
    return new TerritoryItemResponse(code, name, total, parentDistrictId);
  }

  public TerritoryItemResponse toUnmappedNeighborhood(
      String code, Long total, String parentDistrictId) {
    String[] parts = code.split(":", 3);
    String name =
        parts.length < 3 || parts[2].isBlank()
            ? "Bairro informado no CNES"
            : URLDecoder.decode(parts[2], StandardCharsets.UTF_8);
    return new TerritoryItemResponse(code, name, total, parentDistrictId);
  }

  public AnalyticsResponse toAnalyticsResponse(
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
      Instant addedAt) {
    return new AnalyticsResponse(
        "notifications",
        geography,
        new FilterResponse(
            filter.disease(),
            filter.year(),
            filter.month(),
            filter.sex(),
            filter.ageBand(),
            filter.municipalityCode(),
            filter.districtCode(),
            filter.ufCode(),
            filter.regionCode()),
        total,
        new CoverageResponse(status, mapped, unmapped, territorialLevel, reason),
        items,
        sourceExtractedAt,
        addedAt);
  }
}
