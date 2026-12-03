package com.example.nss.veterinary.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record VeterinaryReviewRequest(
    @NotBlank @Pattern(regexp = "VALIDATE|REJECT") String decision,
    @NotBlank @Size(max = 2000) String reason,
    @NotNull @PositiveOrZero Long expectedVersion) {}
