package com.example.nss.veterinary.dto.response;

import java.time.OffsetDateTime;
import java.util.List;

public record AnimalMetadataResponse(
    String sourceDataset,
    String publicationFingerprint,
    OffsetDateTime publishedAt,
    AnimalCoverageResponse coverage,
    List<Integer> availableYears,
    List<String> municipalityOnlyScopes) {}
