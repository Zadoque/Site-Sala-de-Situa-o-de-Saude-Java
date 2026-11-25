package com.example.nss.bulletin.repository;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicBulletinRow(
    UUID id,
    String disease,
    String competence,
    String territoryCode,
    String status,
    String sourceFingerprint,
    String sourceDataset,
    OffsetDateTime createdAt,
    long version) {}
