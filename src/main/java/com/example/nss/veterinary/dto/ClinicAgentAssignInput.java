package com.example.nss.veterinary.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ClinicAgentAssignInput(@NotNull Long userId, @NotBlank String reason) {}
