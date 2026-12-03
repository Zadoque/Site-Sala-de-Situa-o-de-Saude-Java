package com.example.nss.cms.service;

import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.cms.repository.CmsPostRepository;
import com.example.nss.shared.audit.RequestAuditContext;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CmsAuditSupport {
  private final CmsPostRepository repository;
  private final AuditEventRecorder auditWriter;

  void auditRevision(
      long actor,
      String event,
      UUID postId,
      String state,
      String reason,
      RequestAuditContext auditContext) {
    var row = repository.currentDraftAudit(postId);
    auditWriter.recordCmsSuccess(
        actor, event, row.id(), state, row.checksum(), reason, null, auditContext);
  }

  void recordDeniedSafely(
      long actor, String event, UUID resourceId, String reason, RequestAuditContext auditContext) {
    try {
      auditWriter.recordDenied(actor, event, resourceId, reason, auditContext);
    } catch (RuntimeException ignored) {
      // A auditoria não pode alterar a resposta de autorização do recurso protegido.
    }
  }
}
