package com.example.nss.audit.api;

import java.util.UUID;

public interface AuditEventRecorder {
  void recordDenied(long actor, String event, UUID resourceId, String reason);

  void recordCmsSuccess(
      long actor,
      String event,
      UUID revision,
      String state,
      String checksum,
      String reason,
      String previousChecksum);
}
