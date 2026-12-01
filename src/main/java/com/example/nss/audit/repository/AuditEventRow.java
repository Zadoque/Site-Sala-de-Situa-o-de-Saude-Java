package com.example.nss.audit.repository;

import java.time.OffsetDateTime;

public record AuditEventRow(
    long id,
    String eventCode,
    String result,
    String resourceType,
    String resourceId,
    OffsetDateTime occurredAt) {}
