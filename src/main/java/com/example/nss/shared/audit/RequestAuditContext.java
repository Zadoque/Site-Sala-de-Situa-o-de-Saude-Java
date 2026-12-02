package com.example.nss.shared.audit;

public record RequestAuditContext(String requestId, String origin, String path) {}
