package com.example.nss.user.dto.response;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestTracking(
    UUID id, String status, Instant createdAt, Instant emailVerifiedAt) {}
