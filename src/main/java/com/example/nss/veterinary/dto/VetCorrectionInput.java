package com.example.nss.veterinary.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VetCorrectionInput(@NotBlank String kind, @NotBlank @Size(min = 10) String reason, @Valid VetNotificationInput correctedData) {}
