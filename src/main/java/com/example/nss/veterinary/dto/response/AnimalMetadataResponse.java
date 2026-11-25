package com.example.nss.veterinary.dto.response;

import java.util.List;

public record AnimalMetadataResponse(
    String sourceDataset,
    String publicationFingerprint,
    AnimalCoverageResponse coverage,
    List<Integer> availableYears,
    List<String> municipalityOnlyScopes) {}
