package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ClinicStatusRequest(
    @NotBlank @Pattern(regexp = "ACTIVE|INACTIVE") String status, @NotBlank String reason) {}
