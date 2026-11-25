package com.example.nss.audit.dto.response;

import java.time.OffsetDateTime;

public record AuditEventResponse(
    long id,
    String action,
    String result,
    String targetType,
    String targetId,
    OffsetDateTime occurredAt) {}
