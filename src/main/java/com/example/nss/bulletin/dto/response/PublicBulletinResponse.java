package com.example.nss.bulletin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicBulletinResponse(
    UUID id,
    String disease,
    String competence,
    String territoryCode,
    String status,
    String sourceFingerprint,
    String sourceDataset,
    OffsetDateTime createdAt,
    long version,
    String disclaimer) {}
