package com.example.nss.municipal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UploadValidationInput(@NotBlank @Pattern(regexp = "ACCEPT|REJECT|QUARANTINE") String decision, @NotBlank String reason) {}
