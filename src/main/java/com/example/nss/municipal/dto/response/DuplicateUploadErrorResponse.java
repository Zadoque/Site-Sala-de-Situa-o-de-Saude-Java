package com.example.nss.municipal.dto.response;

import java.time.Instant;
import java.util.UUID;

public record DuplicateUploadErrorResponse(
    Instant timestamp,
    int status,
    String code,
    String message,
    UUID existingUploadId,
    String path,
    String requestId) {}
