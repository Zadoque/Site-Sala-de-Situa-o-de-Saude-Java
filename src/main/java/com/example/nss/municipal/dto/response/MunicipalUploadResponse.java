package com.example.nss.municipal.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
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
