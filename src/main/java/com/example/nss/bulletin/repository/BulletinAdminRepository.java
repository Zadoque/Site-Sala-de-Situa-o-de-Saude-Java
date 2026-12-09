package com.example.nss.bulletin.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BulletinAdminRepository {
  private static final String APPROVAL_SCOPE =
      "EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='CHEFE_GERAL')"
          + " OR (EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='AGENTE_EPIDEMIOLOGICO') AND ("
          + "EXISTS (SELECT 1 FROM identity.user_grants g WHERE g.user_id=? AND g.permission_code='bulletin.approve' AND g.status='ACTIVE' AND (g.scope_type IS NULL OR g.scope_type=i.scope_type) AND (g.scope_id IS NULL OR g.scope_id=i.scope_code))"
          + " OR EXISTS (SELECT 1 FROM bulletins.approval_delegations d WHERE d.agent_user_id=? AND d.status='ACTIVE' AND (d.scope_type IS NULL OR d.scope_type=i.scope_type) AND (d.scope_code IS NULL OR d.scope_code=i.scope_code) AND (d.disease_code IS NULL OR d.disease_code=i.disease_code))))";
  private static final String ISSUE_SELECT =
      "SELECT i.id,i.disease_code,i.competence,i.scope_code,COALESCE(r.state,'NONE'),COALESCE(r.source_fingerprint,''),i.source_dataset,i.created_at,i.version "
          + "FROM bulletins.issues i LEFT JOIN bulletins.revisions r ON r.id=COALESCE(i.current_published_revision_id,(SELECT id FROM bulletins.revisions x WHERE x.issue_id=i.id ORDER BY revision_number DESC LIMIT 1)) ";

  private final JdbcTemplate jdbc;

  public BulletinAdminRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public long count(String disease, String competence, long actor) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM bulletins.issues i WHERE (CAST(? AS TEXT) IS NULL OR i.disease_code=?) AND (CAST(? AS TEXT) IS NULL OR i.competence=?) AND ("
            + APPROVAL_SCOPE
            + ")",
        Long.class,
        disease,
        disease,
        competence,
        competence,
        actor,
        actor,
        actor,
        actor);
  }

  public List<PublicBulletinRow> page(
      String disease, String competence, int limit, long offset, long actor) {
    return jdbc.query(
        ISSUE_SELECT
            + "WHERE (CAST(? AS TEXT) IS NULL OR i.disease_code=?) AND (CAST(? AS TEXT) IS NULL OR i.competence=?) AND ("
            + APPROVAL_SCOPE
            + ") ORDER BY i.competence DESC,i.id DESC LIMIT ? OFFSET ?",
        (rs, row) -> map(rs),
        disease,
        disease,
        competence,
        competence,
        actor,
        actor,
        actor,
        actor,
        limit,
        offset);
  }

  public long userId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }

  public void lockIssue(UUID id, long expectedVersion) {
    jdbc.queryForObject(
        "SELECT id FROM bulletins.issues WHERE id=? AND version=? FOR UPDATE",
        UUID.class,
        id,
        expectedVersion);
  }

  public boolean canApprove(long actor, UUID id) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "SELECT EXISTS (SELECT 1 FROM bulletins.issues i WHERE i.id=? AND ("
                + APPROVAL_SCOPE
                + "))",
            Boolean.class,
            id,
            actor,
            actor,
            actor,
            actor));
  }

  public UUID latestRevision(UUID issue) {
    return jdbc.queryForObject(
        "SELECT id FROM bulletins.revisions WHERE issue_id=? ORDER BY revision_number DESC LIMIT 1",
        UUID.class,
        issue);
  }

  public boolean publish(UUID issue, UUID revision, long actor, long version, String reason) {
    if (jdbc.update(
            "UPDATE bulletins.revisions SET state='PUBLISHED',approved_by=?,approved_at=now(),reason=? WHERE id=? AND state='PENDING_REVIEW'",
            actor,
            reason,
            revision)
        != 1) return false;
    jdbc.update(
        "UPDATE bulletins.revisions SET state='SUPERSEDED' WHERE issue_id=? AND state='PUBLISHED' AND id<>?",
        issue,
        revision);
    if (jdbc.update(
            "UPDATE bulletins.issues SET current_published_revision_id=?,version=version+1,updated_at=now() WHERE id=? AND version=?",
            revision,
            issue,
            version)
        != 1) throw new IllegalStateException("versão do boletim alterada durante publicação");
    return true;
  }

  public boolean reject(UUID issue, UUID revision, long actor, long version, String reason) {
    if (jdbc.update(
            "UPDATE bulletins.revisions SET state='REJECTED',approved_by=?,approved_at=now(),reason=? WHERE id=? AND state='PENDING_REVIEW'",
            actor,
            reason,
            revision)
        != 1) return false;
    if (jdbc.update(
            "UPDATE bulletins.issues SET version=version+1,updated_at=now() WHERE id=? AND version=?",
            issue,
            version)
        != 1) throw new IllegalStateException("versão do boletim alterada durante rejeição");
    return true;
  }

  public int unpublish(UUID issue) {
    return jdbc.update(
        "UPDATE bulletins.revisions SET state='UNPUBLISHED' WHERE issue_id=? AND state='PUBLISHED'",
        issue);
  }

  public void recordUnpublished(long actor, UUID issue, long version, String reason) {
    jdbc.update(
        "INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,resource_type,resource_id,metadata) VALUES (?,'BULLETIN_UNPUBLISHED','SUCCESS','BULLETIN',?,jsonb_build_object('reason',?::text,'version',?::bigint))",
        actor,
        issue.toString(),
        reason,
        version);
  }

  public boolean insertIdempotency(long actor, String route, UUID key, String requestHash) {
    return jdbc.update(
            "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?,?,?,?, 'PROCESSING',now()+interval '24 hours') ON CONFLICT DO NOTHING",
            Long.toString(actor),
            route,
            key,
            requestHash)
        == 1;
  }

  public String completedIdempotencyResponse(
      long actor, String route, UUID key, String requestHash) {
    return jdbc.query(
        "SELECT response_body::text FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=? AND request_sha256=? AND status='COMPLETED'",
        rs -> rs.next() ? rs.getString(1) : null,
        Long.toString(actor),
        route,
        key,
        requestHash);
  }

  public void completeIdempotency(long actor, String route, UUID key, String response) {
    if (jdbc.update(
            "UPDATE operational.idempotency_records SET status='COMPLETED',http_status=200,response_body=?::jsonb,resource_ref=?,completed_at=now() WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='PROCESSING'",
            response,
            key.toString(),
            Long.toString(actor),
            route,
            key)
        != 1) throw new IllegalStateException("registro de idempotência não foi concluído");
  }

  public void clearPublishedRevision(UUID issue, long version) {
    jdbc.update(
        "UPDATE bulletins.issues SET current_published_revision_id=NULL,version=version+1,updated_at=now() WHERE id=? AND version=?",
        issue,
        version);
  }

  public PublicBulletinRow current(UUID id) {
    return jdbc.queryForObject(ISSUE_SELECT + "WHERE i.id=?", (rs, row) -> map(rs), id);
  }

  private PublicBulletinRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new PublicBulletinRow(
        rs.getObject(1, UUID.class),
        rs.getString(2),
        rs.getString(3),
        rs.getString(4),
        rs.getString(5),
        rs.getString(6),
        rs.getString(7),
        rs.getObject(8, java.time.OffsetDateTime.class),
        rs.getLong(9));
  }
}
