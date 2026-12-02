package com.example.nss.municipal.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MunicipalUploadResponse(
    @NotNull UUID id,
    @NotNull String municipalityIbge,
    String disease,
    String competence,
    @NotNull String sha256,
    @NotNull String status,
    UUID supersedesUploadId,
    long effectiveLimitBytes,
    String reportUrl) {}
