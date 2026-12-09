package com.example.nss.audit.dto.request;

public record AuditEventsRequest(Long actorId, String action, int page, int size) {}
