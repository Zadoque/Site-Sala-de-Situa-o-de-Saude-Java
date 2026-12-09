package com.example.nss.veterinary.dto.response;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record AnimalMetadataResponse(
    String sourceDataset,
    String publicationFingerprint,
    OffsetDateTime publishedAt,
    AnimalCoverageResponse coverage,
    List<Integer> availableYears,
    Map<String, List<Integer>> availableMonthsByYear,
    List<String> municipalityOnlyScopes) {}
