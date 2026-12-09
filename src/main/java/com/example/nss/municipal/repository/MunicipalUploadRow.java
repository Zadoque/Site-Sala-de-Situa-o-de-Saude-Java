package com.example.nss.municipal.repository;

import java.util.UUID;

public record MunicipalUploadRow(
    UUID id,
    String municipalityIbge,
    String disease,
    String competence,
    String sha256,
    String status,
    UUID supersedesUploadId,
    long effectiveLimitBytes) {}
