package com.example.nss.municipal.dto.response;

import java.util.UUID;

public record MunicipalUploadResponse(
    UUID id,
    String municipalityIbge,
    String disease,
    String competence,
    String sha256,
    String status,
    UUID supersedesUploadId,
    long effectiveLimitBytes,
    String reportUrl) {}
