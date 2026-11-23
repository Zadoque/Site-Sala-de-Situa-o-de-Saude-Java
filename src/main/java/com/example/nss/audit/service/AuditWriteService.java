package com.example.nss.audit.service;

import com.example.nss.shared.security.RequestIdFilter;
import com.example.nss.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Service
@RequiredArgsConstructor
public class AuditWriteService {
  private final JdbcTemplate jdbc;
  private final UserRepository users;

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordDenied(long actor, String event, UUID resourceId, String reason) {
    HttpServletRequest request = currentRequest();
    Object rawRequestId = request == null ? null : request.getAttribute(RequestIdFilter.ATTRIBUTE);
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = request == null ? null : request.getHeader("Origin");
    jdbc.update("INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,role_snapshot,resource_type,resource_id,request_id,metadata) "
        + "VALUES (?,?,'DENIED',?, 'CMS_POST',?, ?, jsonb_build_object('reason',CAST(? AS text),'origin',CAST(? AS text),'requestId',CAST(? AS text)))",
        actor, event, roleSnapshot(actor), resourceId.toString(), requestId, reason, origin, requestIdValue);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordAuthorizationDenied(String principal, String reason) {
    Long actor = principal == null ? null : users.findByEmailIgnoreCase(principal).map(user -> user.getId()).orElse(null);
    HttpServletRequest request = currentRequest();
    Object rawRequestId = request == null ? null : request.getAttribute(RequestIdFilter.ATTRIBUTE);
    UUID requestId = parseUuid(rawRequestId);
    String requestIdValue = rawRequestId == null ? null : rawRequestId.toString();
    String origin = request == null ? null : request.getHeader("Origin");
    jdbc.update("INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,role_snapshot,resource_type,resource_id,request_id,metadata) "
        + "VALUES (?, 'AUTHORIZATION_DENIED', 'DENIED', ?, 'HTTP', ?, ?, jsonb_build_object('reason',CAST(? AS text),'origin',CAST(? AS text),'requestId',CAST(? AS text)))",
        actor, effectiveRoleSnapshot(), request == null ? null : request.getRequestURI(), requestId,
        reason, origin, requestIdValue);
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
    return jdbc.queryForObject("SELECT string_agg(r.code, ',' ORDER BY r.code) FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE'", String.class, actor);
  }

  private HttpServletRequest currentRequest() {
    var attributes = RequestContextHolder.getRequestAttributes();
    return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
  }

  private UUID parseUuid(Object value) {
    try { return value == null ? null : UUID.fromString(value.toString()); }
    catch (IllegalArgumentException ignored) { return null; }
  }
}
