package com.example.nss.veterinary.repository;

import java.time.OffsetDateTime;
import java.util.List;

public record AnimalMetadataSnapshot(
    String sourceDataset,
    String publicationFingerprint,
    String geographicLevel,
    String geographicBasis,
    long totalCases,
    long mappedCases,
    long unknownTerritoryCases,
    long unknownAgeCases,
    List<String> unavailableDimensions,
    List<Integer> availableYears,
    OffsetDateTime publishedAt) {}
