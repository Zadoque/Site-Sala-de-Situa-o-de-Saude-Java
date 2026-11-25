package com.example.nss.veterinary.dto.response;

import java.time.Instant;
import java.util.UUID;

public record VetNotificationResponse(
    UUID id,
    UUID clinicId,
    String status,
    String protocol,
    Instant createdAt,
    long dataVersion,
    String sourceDataset) {}
