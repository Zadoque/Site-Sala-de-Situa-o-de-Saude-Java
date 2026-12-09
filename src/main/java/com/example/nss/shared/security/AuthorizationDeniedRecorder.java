package com.example.nss.shared.security;

import com.example.nss.shared.audit.RequestAuditContext;

@FunctionalInterface
public interface AuthorizationDeniedRecorder {
  void recordAuthorizationDenied(Long actorId, String reason, RequestAuditContext context);
}
