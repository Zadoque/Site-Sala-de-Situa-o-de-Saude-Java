package com.example.nss.veterinary.repository;

import java.time.Instant;
import java.util.UUID;

public record VetNotificationRow(
    UUID id, UUID clinicId, String status, Instant createdAt, long dataVersion) {}
