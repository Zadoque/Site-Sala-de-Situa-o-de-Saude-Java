package com.example.nss.bulletin.repository;

import com.example.nss.bulletin.entity.BulletinAutoScope;
import com.example.nss.bulletin.entity.BulletinPublication;
import com.example.nss.bulletin.entity.BulletinPublicationTotals;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BulletinCheckpointRepository {
  private final JdbcTemplate analytics;
  private final JdbcTemplate jdbc;

  public BulletinCheckpointRepository(
      @Qualifier("analyticsJdbcTemplate") JdbcTemplate analytics, JdbcTemplate jdbc) {
    this.analytics = analytics;
    this.jdbc = jdbc;
  }

  public List<BulletinPublication> publications() {
    return analytics.query(
        "SELECT disease_codigo,ano,batch_id,COALESCE(geographic_scope_sha256,''),max(published_at) FROM analytics.pipeline_publications GROUP BY disease_codigo,ano,batch_id,geographic_scope_sha256",
        (rs, row) ->
            new BulletinPublication(
                rs.getString(1), rs.getInt(2), rs.getString(3), rs.getString(4)));
  }

  public void observe(BulletinPublication publication) {
    jdbc.update(
        "INSERT INTO bulletins.publication_checkpoints(disease_code,year,batch_id,geographic_scope_sha256,observed_at,result) VALUES(?,?,?,?,now(),'SEEN') ON CONFLICT(disease_code,year,batch_id,geographic_scope_sha256) DO UPDATE SET observed_at=now(),result=CASE WHEN bulletins.publication_checkpoints.result='GENERATED' THEN 'GENERATED' ELSE 'SEEN' END",
        publication.disease(),
        publication.year(),
        publication.batch(),
        publication.scopeHash());
  }

  public List<BulletinAutoScope> enabledScopes(String disease) {
    return jdbc.query(
        "SELECT disease_code,scope_type,scope_code,source_dataset FROM bulletins.auto_scopes WHERE enabled=true AND disease_code=?",
        (rs, row) ->
            new BulletinAutoScope(
                rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
        disease);
  }

  public BulletinPublicationTotals totals(
      BulletinPublication publication, BulletinAutoScope scope) {
    String predicate =
        switch (scope.type()) {
          case "BRAZIL" -> "TRUE";
          case "STATE" -> "left(cd_mun,2)=?";
          case "MUNICIPALITY" -> "cd_mun=?";
          default -> "FALSE";
        };
    String batchAndScope = "batch_id=? AND COALESCE(geographic_scope_sha256,'')=? AND ";
    Object[] args =
        "BRAZIL".equals(scope.type())
            ? new Object[] {
              publication.disease(),
              publication.year(),
              publication.batch(),
              publication.scopeHash()
            }
            : new Object[] {
              publication.disease(),
              publication.year(),
              publication.batch(),
              publication.scopeHash(),
              scope.code()
            };
    return analytics.queryForObject(
        "SELECT COALESCE(sum(groups_total),0),COALESCE(sum(cases_total),0),max(published_at) FROM analytics.pipeline_publications WHERE disease_codigo=? AND ano=? AND "
            + batchAndScope
            + predicate,
        (rs, row) ->
            new BulletinPublicationTotals(
                rs.getLong(1), rs.getLong(2), rs.getObject(3, java.time.OffsetDateTime.class)),
        args);
  }

  public void createIssue(
      UUID id, BulletinPublication publication, BulletinAutoScope scope, String competence) {
    jdbc.update(
        "INSERT INTO bulletins.issues(id,disease_code,scope_type,scope_code,competence,source_dataset) VALUES(?,?,?,?,?,?) ON CONFLICT(disease_code,scope_type,scope_code,competence,source_dataset) DO NOTHING",
        id,
        publication.disease(),
        scope.type(),
        scope.code(),
        competence,
        scope.dataset());
  }

  public UUID lockIssue(
      BulletinPublication publication, BulletinAutoScope scope, String competence) {
    return jdbc.queryForObject(
        "SELECT id FROM bulletins.issues WHERE disease_code=? AND scope_type=? AND scope_code=? AND competence=? AND source_dataset=? FOR UPDATE",
        UUID.class,
        publication.disease(),
        scope.type(),
        scope.code(),
        competence,
        scope.dataset());
  }

  public void supersedePending(UUID issue, String fingerprint) {
    jdbc.update(
        "UPDATE bulletins.revisions SET state='SUPERSEDED' WHERE issue_id=? AND state='PENDING_REVIEW' AND source_fingerprint<>?",
        issue,
        fingerprint);
  }

  public boolean revisionExists(UUID issue, String fingerprint) {
    Integer count =
        jdbc.queryForObject(
            "SELECT count(*) FROM bulletins.revisions WHERE issue_id=? AND source_fingerprint=?",
            Integer.class,
            issue,
            fingerprint);
    return count != null && count > 0;
  }

  public int nextRevisionNumber(UUID issue) {
    return jdbc.queryForObject(
        "SELECT COALESCE(max(revision_number),0)+1 FROM bulletins.revisions WHERE issue_id=?",
        Integer.class,
        issue);
  }

  public int insertRevision(UUID id, UUID issue, int number, String fingerprint, String snapshot) {
    return jdbc.update(
        "INSERT INTO bulletins.revisions(id,issue_id,revision_number,source_fingerprint,snapshot_json,state) VALUES(?,?,?,?,?::jsonb,'PENDING_REVIEW') ON CONFLICT DO NOTHING",
        id,
        issue,
        number,
        fingerprint,
        snapshot);
  }

  public void markGenerated(BulletinPublication publication) {
    jdbc.update(
        "UPDATE bulletins.publication_checkpoints SET result='GENERATED',processed_at=now() WHERE disease_code=? AND year=? AND batch_id=? AND geographic_scope_sha256=?",
        publication.disease(),
        publication.year(),
        publication.batch(),
        publication.scopeHash());
  }

  public void enqueueReviewNotification(UUID id, String recipient, String payload, UUID revision) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'BULLETIN_PENDING_REVIEW', 'BULLETIN_PENDING_REVIEW', ?, ?::jsonb, ?)",
        id,
        recipient,
        payload,
        "bulletin-review:" + revision);
  }
}
