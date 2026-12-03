package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ClinicCreateRequest(
    @NotBlank @Size(min = 2, max = 250) String name,
    @NotBlank @Pattern(regexp = "[0-9]{7}") String municipalityIbge,
    @Pattern(regexp = "[0-9]{8}") String postalCode,
    String address,
    String cnpj,
    @NotBlank String source) {}
