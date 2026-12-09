package com.example.nss.user.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestStatusResponse(
    UUID id,
    String status,
    Instant createdAt,
    Instant emailVerifiedAt,
    String applicantName,
    String email,
    String justification,
    java.util.List<String> requestedPermissions,
    java.util.List<String> approvedPermissions) {}
