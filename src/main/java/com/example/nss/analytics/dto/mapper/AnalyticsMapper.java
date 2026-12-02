package com.example.nss.analytics.dto.mapper;

import com.example.nss.analytics.dto.response.DiseaseListResponse;
import com.example.nss.analytics.dto.response.MetadataResponse;
import com.example.nss.analytics.dto.request.EpidemiologyExportRequest;
import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.entity.MetadataResult;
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

  public DiseaseListResponse toDiseaseListResponse(java.util.List<String> diseases) {
    return new DiseaseListResponse(diseases);
  }

  public MetadataResponse toResponse(MetadataResult value) {
    return new MetadataResponse(
        value.availableYears(),
        value.availableMonthsByYear(),
        value.supportedGeographies(),
        value.supportedAgeBands(),
        value.supportedSexes(),
        value.municipalityOnlyScopes().stream()
            .map(scope -> new MetadataResponse.MunicipalityOnlyScope(scope.disease(), scope.year()))
            .toList(),
        value.publicationFingerprint());
  }
}
