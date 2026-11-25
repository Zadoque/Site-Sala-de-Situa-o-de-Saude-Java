package com.example.nss.audit.service;

import com.example.nss.audit.repository.AuditRepository;
import com.example.nss.shared.security.RequestIdFilter;
import com.example.nss.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@RequiredArgsConstructor
public class AuditWriteService {
  private final AuditRepository repository;
  private final UserRepository users;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordDenied(long actor, String event, UUID resourceId, String reason) {
    HttpServletRequest request = currentRequest();
    Object rawRequestId = request == null ? null : request.getAttribute(RequestIdFilter.ATTRIBUTE);
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = request == null ? null : request.getHeader("Origin");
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
  public void recordAuthorizationDenied(String principal, String reason) {
    Long actor =
        principal == null
            ? null
            : users.findByEmailIgnoreCase(principal).map(user -> user.getId()).orElse(null);
    HttpServletRequest request = currentRequest();
    Object rawRequestId = request == null ? null : request.getAttribute(RequestIdFilter.ATTRIBUTE);
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = request == null ? null : request.getHeader("Origin");
    repository.recordAuthorizationDenied(
        actor,
        effectiveRoleSnapshot(),
        request == null ? null : request.getRequestURI(),
        requestId,
        reason,
        origin,
        requestIdValue);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordCmsSuccess(
      long actor,
      String event,
      UUID revision,
      String state,
      String checksum,
      String reason,
      String previousChecksum) {
    HttpServletRequest request = currentRequest();
    Object rawRequestId = request == null ? null : request.getAttribute(RequestIdFilter.ATTRIBUTE);
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = request == null ? null : request.getHeader("Origin");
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

  private HttpServletRequest currentRequest() {
    var attributes = RequestContextHolder.getRequestAttributes();
    return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
  }

  private UUID parseUuid(Object value) {
    try {
      return value == null ? null : UUID.fromString(value.toString());
    } catch (IllegalArgumentException ignored) {
      return null;
    }
  }
}
