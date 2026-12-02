package com.example.nss.audit.service;

import com.example.nss.shared.audit.RequestAuditContext;
import java.util.UUID;

public interface AuditEventRecorder {
  void recordDenied(
      long actor, String event, UUID resourceId, String reason, RequestAuditContext context);

  void recordCmsSuccess(
      long actor,
      String event,
      UUID revision,
      String state,
      String checksum,
      String reason,
      String previousChecksum,
      RequestAuditContext context);
}
