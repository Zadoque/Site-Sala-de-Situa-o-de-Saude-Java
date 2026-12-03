package com.example.nss.user.entity;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestStatus(
    UUID id,
    String status,
    Instant createdAt,
    Instant emailVerifiedAt,
    String applicantName,
    String email,
    String justification,
    java.util.List<String> requestedPermissions,
    java.util.List<String> approvedPermissions) {}
