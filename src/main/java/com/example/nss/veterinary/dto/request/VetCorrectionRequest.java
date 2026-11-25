package com.example.nss.veterinary.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VetCorrectionRequest(
    @NotBlank String kind,
    @NotBlank @Size(min = 10) String reason,
    @Valid VetNotificationRequest correctedData) {}
