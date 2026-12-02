package com.example.nss.bulletin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record BulletinDecisionRequest(
    @NotBlank String decision, @NotNull Long expectedVersion, String reason) {}
