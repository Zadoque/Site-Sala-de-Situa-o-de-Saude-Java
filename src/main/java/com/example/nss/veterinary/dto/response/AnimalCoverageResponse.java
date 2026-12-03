package com.example.nss.veterinary.dto.response;

import java.util.List;

public record AnimalCoverageResponse(
    String status,
    long eligibleRecords,
    long mappedRecords,
    long unknownTerritoryRecords,
    long unknownAgeRecords,
    List<String> unavailableDimensions) {}
