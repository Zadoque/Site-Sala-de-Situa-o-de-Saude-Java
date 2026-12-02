package com.example.nss.bulletin.dto.request;

import jakarta.validation.constraints.NotBlank;

public record BulletinDecisionRequest(
    @NotBlank String decision, long expectedVersion, String reason) {}
