package com.example.nss.audit.repository;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditRepository {
  private final JdbcTemplate jdbc;

  public AuditRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public long userId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }

  public long countEvents(long actor, String event) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM audit.user_activity_events WHERE actor_user_id=? AND (CAST(? AS text) IS NULL OR event_code=?)",
        Long.class,
        actor,
        event,
        event);
  }

  public List<AuditEventProjection> pageEvents(long actor, String event, int size, int offset) {
    return jdbc.query(
        "SELECT id,event_code,result,resource_type,resource_id,occurred_at FROM audit.user_activity_events WHERE actor_user_id=? AND (CAST(? AS text) IS NULL OR event_code=?) ORDER BY occurred_at DESC,id DESC LIMIT ? OFFSET ?",
        (rs, row) ->
            new AuditEventProjection(
                rs.getLong("id"),
                rs.getString("event_code"),
                rs.getString("result"),
                rs.getString("resource_type"),
                rs.getString("resource_id"),
                rs.getObject("occurred_at", java.time.OffsetDateTime.class)),
        actor,
        event,
        event,
        size,
        offset);
  }

  public String roleSnapshot(long actor) {
    return jdbc.queryForObject(
        "SELECT string_agg(r.code, ',' ORDER BY r.code) FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE'",
        String.class,
        actor);
  }

  public void recordDenied(
      long actor,
      String event,
      String roleSnapshot,
      String resourceId,
      java.util.UUID requestId,
      String reason,
      String origin,
      String requestIdValue) {
    jdbc.update(
        "INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,role_snapshot,resource_type,resource_id,request_id,metadata) "
            + "VALUES (?,?,'DENIED',?, 'CMS_POST',?, ?, jsonb_build_object('reason',CAST(? AS text),'origin',CAST(? AS text),'requestId',CAST(? AS text)))",
        actor,
        event,
        roleSnapshot,
        resourceId,
        requestId,
        reason,
        origin,
        requestIdValue);
  }

  public void recordAuthorizationDenied(
      Long actor,
      String roleSnapshot,
      String resourceId,
      java.util.UUID requestId,
      String reason,
      String origin,
      String requestIdValue) {
    jdbc.update(
        "INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,role_snapshot,resource_type,resource_id,request_id,metadata) "
            + "VALUES (?, 'AUTHORIZATION_DENIED', 'DENIED', ?, 'HTTP', ?, ?, jsonb_build_object('reason',CAST(? AS text),'origin',CAST(? AS text),'requestId',CAST(? AS text)))",
        actor,
        roleSnapshot,
        resourceId,
        requestId,
        reason,
        origin,
        requestIdValue);
  }

  public void recordCmsSuccess(
      long actor,
      String event,
      String roleSnapshot,
      String revisionId,
      java.util.UUID requestId,
      String state,
      String checksum,
      String previousChecksum,
      String reason,
      String origin,
      String requestIdValue) {
    jdbc.update(
        "INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,role_snapshot,resource_type,resource_id,request_id,metadata) "
            + "VALUES (?,?,'SUCCESS',?, 'CMS_POST_REVISION',?, ?, jsonb_build_object('state',CAST(? AS text),'contentSha256',CAST(? AS text),'previousContentSha256',CAST(? AS text),'reason',CAST(? AS text),'origin',CAST(? AS text),'requestId',CAST(? AS text)))",
        actor,
        event,
        roleSnapshot,
        revisionId,
        requestId,
        state,
        checksum,
        previousChecksum,
        reason,
        origin,
        requestIdValue);
  }
}
