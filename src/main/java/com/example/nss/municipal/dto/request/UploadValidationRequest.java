package com.example.nss.municipal.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UploadValidationRequest(
    @NotBlank @Pattern(regexp = "ACCEPT|REJECT|QUARANTINE") String decision,
    @NotBlank String reason) {}
