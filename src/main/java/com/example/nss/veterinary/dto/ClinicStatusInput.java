package com.example.nss.veterinary.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ClinicStatusInput(@NotBlank @Pattern(regexp = "ACTIVE|INACTIVE") String status, @NotBlank String reason) {}
