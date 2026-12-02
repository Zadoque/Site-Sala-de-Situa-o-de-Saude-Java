package com.example.nss.audit.service;

import com.example.nss.audit.repository.AuditRepository;
import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.security.AuthorizationDeniedRecorder;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditWriteService implements AuthorizationDeniedRecorder, AuditEventRecorder {
  private final AuditRepository repository;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  @Override
  public void recordDenied(
      long actor, String event, UUID resourceId, String reason, RequestAuditContext context) {
    String rawRequestId = context == null ? null : context.requestId();
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = context == null ? null : context.origin();
    repository.recordDenied(
        actor,
        event,
        roleSnapshot(actor),
        resourceId.toString(),
        requestId,
        reason,
        origin,
        requestIdValue);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  @Override
  public void recordAuthorizationDenied(
      Long actorId, String reason, RequestAuditContext context) {
    String rawRequestId = context == null ? null : context.requestId();
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = context == null ? null : context.origin();
    repository.recordAuthorizationDenied(
        actorId,
        effectiveRoleSnapshot(),
        context == null ? null : context.path(),
        requestId,
        reason,
        origin,
        requestIdValue);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  @Override
  public void recordCmsSuccess(
      long actor,
      String event,
      UUID revision,
      String state,
      String checksum,
      String reason,
      String previousChecksum,
      RequestAuditContext context) {
    String rawRequestId = context == null ? null : context.requestId();
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = context == null ? null : context.origin();
    repository.recordCmsSuccess(
        actor,
        event,
        roleSnapshot(actor),
        revision.toString(),
        requestId,
        state,
        checksum,
        previousChecksum,
        reason,
        origin,
        requestIdValue);
  }

  private String effectiveRoleSnapshot() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null) return null;
    return authentication.getAuthorities().stream()
        .map(authority -> authority.getAuthority().replaceFirst("^ROLE_", ""))
        .sorted()
        .reduce((left, right) -> left + "," + right)
        .orElse(null);
  }

  private String roleSnapshot(long actor) {
    return repository.roleSnapshot(actor);
  }

  private UUID parseUuid(Object value) {
    try {
      return value == null ? null : UUID.fromString(value.toString());
    } catch (IllegalArgumentException ignored) {
      return null;
    }
  }
}
