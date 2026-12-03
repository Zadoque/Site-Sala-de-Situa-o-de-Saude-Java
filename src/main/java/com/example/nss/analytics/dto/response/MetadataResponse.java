package com.example.nss.analytics.dto.response;

import java.util.List;
import java.util.Map;

public record MetadataResponse(
    List<Integer> availableYears,
    Map<String, List<Integer>> availableMonthsByYear,
    Map<String, Map<String, List<Integer>>> availableMonthsByDiseaseAndYear,
    List<String> supportedGeographies,
    List<String> supportedAgeBands,
    List<String> supportedSexes,
    List<MunicipalityOnlyScopeResponse> municipalityOnlyScopes,
    String publicationFingerprint) {}
