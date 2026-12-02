package com.example.nss.analytics.dto.response;

import java.util.List;
import java.util.Map;

public record MetadataResponse(
    List<Integer> availableYears,
    Map<String, List<Integer>> availableMonthsByYear,
    List<String> supportedGeographies,
    List<String> supportedAgeBands,
    List<String> supportedSexes,
    List<MunicipalityOnlyScopeResponse> municipalityOnlyScopes,
    String publicationFingerprint) {
  public MetadataResponse(
      List<Integer> availableYears,
      Map<String, List<Integer>> availableMonthsByYear,
      List<String> supportedGeographies,
      List<String> supportedAgeBands,
      List<String> supportedSexes) {
    this(
        availableYears,
        availableMonthsByYear,
        supportedGeographies,
        supportedAgeBands,
        supportedSexes,
        List.of(),
        "UNAVAILABLE");
  }

  public MetadataResponse(
      List<Integer> availableYears,
      Map<String, List<Integer>> availableMonthsByYear,
      List<String> supportedGeographies,
      List<String> supportedAgeBands,
      List<String> supportedSexes,
      List<MunicipalityOnlyScopeResponse> municipalityOnlyScopes) {
    this(
        availableYears,
        availableMonthsByYear,
        supportedGeographies,
        supportedAgeBands,
        supportedSexes,
        municipalityOnlyScopes,
        "UNAVAILABLE");
  }
}
