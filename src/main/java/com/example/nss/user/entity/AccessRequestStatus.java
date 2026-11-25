package com.example.nss.user.entity;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestStatus(
    UUID id, String status, Instant createdAt, Instant emailVerifiedAt) {}
