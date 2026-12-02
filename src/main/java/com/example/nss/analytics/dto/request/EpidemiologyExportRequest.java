package com.example.nss.analytics.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record EpidemiologyExportRequest(
    @NotBlank String disease,
    @NotNull Integer year,
    @NotNull Integer month,
    @NotBlank String geography) {}
