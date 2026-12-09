package com.example.nss.veterinary.dto.response;

import java.time.OffsetDateTime;
import java.util.List;

public record AnimalEpidemiologyResponse(
    String metric,
    String disease,
    String sourceDataset,
    String publicationFingerprint,
    OffsetDateTime publishedAt,
    String definitionVersion,
    String geographicBasis,
    String geographicLevel,
    List<AnimalMapItemResponse> items,
    AnimalCoverageResponse coverage,
    String disclaimer) {}
