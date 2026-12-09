package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ClinicAgentAssignRequest(@NotNull Long userId, @NotBlank String reason) {}
