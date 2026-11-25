package com.example.nss.audit.repository;

import java.time.OffsetDateTime;

public record AuditEventProjection(
    long id,
    String eventCode,
    String result,
    String resourceType,
    String resourceId,
    OffsetDateTime occurredAt) {}
