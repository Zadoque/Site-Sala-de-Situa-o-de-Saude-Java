package com.example.nss.bulletin.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PublicationCheckpointWorker {
  @Qualifier("analyticsJdbcTemplate") private final JdbcTemplate analytics;
  private final JdbcTemplate jdbc;
  @Value("${nss.bulletins.worker-enabled:false}") private boolean enabled;
  @Value("${nss.bulletins.review-recipient:}") private String reviewRecipient;

  @Scheduled(fixedDelayString = "${nss.bulletins.poll-ms:60000}")
  @Transactional
  public void poll() {
    if (!enabled) return;
    List<Publication> publications = analytics.query("SELECT disease_codigo,ano,batch_id,COALESCE(geographic_scope_sha256,''),max(published_at) FROM analytics.pipeline_publications GROUP BY disease_codigo,ano,batch_id,geographic_scope_sha256", (rs,row) -> new Publication(rs.getString(1),rs.getInt(2),rs.getString(3),rs.getString(4)));
    for (Publication p : publications) {
      jdbc.update("INSERT INTO bulletins.publication_checkpoints(disease_code,year,batch_id,geographic_scope_sha256,observed_at,result) VALUES(?,?,?,?,now(),'SEEN') ON CONFLICT(disease_code,year,batch_id,geographic_scope_sha256) DO UPDATE SET observed_at=now(),result=CASE WHEN bulletins.publication_checkpoints.result='GENERATED' THEN 'GENERATED' ELSE 'SEEN' END",p.disease(),p.year(),p.batch(),p.scope());
      generateEnabled(p);
    }
  }

  private void generateEnabled(Publication p) {
    List<Scope> scopes = jdbc.query("SELECT disease_code,scope_type,scope_code,source_dataset FROM bulletins.auto_scopes WHERE enabled=true AND disease_code=?", (rs,row) -> new Scope(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4)), p.disease());
    for (Scope s : scopes) {
      String predicate = switch (s.type()) { case "BRAZIL" -> "TRUE"; case "STATE" -> "left(cd_mun,2)=?"; case "MUNICIPALITY" -> "cd_mun=?"; default -> "FALSE"; };
      String batchAndScope = "batch_id=? AND COALESCE(geographic_scope_sha256,'')=? AND ";
      Object[] scopedArgs = "BRAZIL".equals(s.type())
          ? new Object[]{p.disease(), p.year(), p.batch(), p.scope()}
          : new Object[]{p.disease(), p.year(), p.batch(), p.scope(), s.code()};
      var totals = analytics.queryForObject("SELECT COALESCE(sum(groups_total),0),COALESCE(sum(cases_total),0),max(published_at) FROM analytics.pipeline_publications WHERE disease_codigo=? AND ano=? AND " + batchAndScope + predicate, (rs,row) -> new Object[]{rs.getLong(1),rs.getLong(2),rs.getTimestamp(3)}, scopedArgs);
      if (totals == null || totals[2] == null) continue;
      String competence = p.year() + "-" + String.format("%02d", ((java.sql.Timestamp) totals[2]).toLocalDateTime().getMonthValue());
      String snapshot = "{\"disease\":\""+p.disease()+"\",\"competence\":\""+competence+"\",\"scopeType\":\""+s.type()+"\",\"scopeCode\":\""+s.code()+"\",\"sourceDataset\":\""+s.dataset()+"\",\"batchId\":\""+p.batch()+"\",\"groupsTotal\":"+totals[0]+",\"casesTotal\":"+totals[1]+"}";
      String fingerprint = sha256(snapshot);
      UUID generated = UUID.randomUUID();
      jdbc.update("INSERT INTO bulletins.issues(id,disease_code,scope_type,scope_code,competence,source_dataset) VALUES(?,?,?,?,?,?) ON CONFLICT(disease_code,scope_type,scope_code,competence,source_dataset) DO NOTHING",generated,p.disease(),s.type(),s.code(),competence,s.dataset());
      UUID issue = jdbc.queryForObject("SELECT id FROM bulletins.issues WHERE disease_code=? AND scope_type=? AND scope_code=? AND competence=? AND source_dataset=? FOR UPDATE",UUID.class,p.disease(),s.type(),s.code(),competence,s.dataset());
      jdbc.update("UPDATE bulletins.revisions SET state='SUPERSEDED' WHERE issue_id=? AND state='PENDING_REVIEW' AND source_fingerprint<>?",issue,fingerprint);
      Integer existing = jdbc.queryForObject("SELECT count(*) FROM bulletins.revisions WHERE issue_id=? AND source_fingerprint=?",Integer.class,issue,fingerprint);
      if (existing != null && existing > 0) continue;
      Integer next = jdbc.queryForObject("SELECT COALESCE(max(revision_number),0)+1 FROM bulletins.revisions WHERE issue_id=?",Integer.class,issue);
      UUID revision = UUID.randomUUID();
      int inserted = jdbc.update("INSERT INTO bulletins.revisions(id,issue_id,revision_number,source_fingerprint,snapshot_json,state) VALUES(?,?,?,?,?::jsonb,'PENDING_REVIEW') ON CONFLICT DO NOTHING",revision,issue,next,fingerprint,snapshot);
      if (inserted == 1) enqueueReviewNotification(revision, p, competence, fingerprint);
      jdbc.update("UPDATE bulletins.publication_checkpoints SET result='GENERATED',processed_at=now() WHERE disease_code=? AND year=? AND batch_id=? AND geographic_scope_sha256=?",p.disease(),p.year(),p.batch(),p.scope());
    }
  }

  private void enqueueReviewNotification(UUID revision, Publication publication, String competence, String fingerprint) {
    if (reviewRecipient == null || reviewRecipient.isBlank()) return;
    String payload = "{\"values\":{\"disease\":\"" + jsonValue(publication.disease())
        + "\",\"competence\":\"" + jsonValue(competence) + "\",\"fingerprint\":\""
        + jsonValue(fingerprint) + "\"}}";
    jdbc.update("INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) VALUES(?, 'BULLETIN_PENDING_REVIEW', 'BULLETIN_PENDING_REVIEW', ?, ?::jsonb, ?)",
        UUID.randomUUID(), reviewRecipient.trim(), payload, "bulletin-review:" + revision);
  }

  private String jsonValue(String value) {
    return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
  }
  private String sha256(String value) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch(Exception e){ throw new IllegalStateException(e); } }
  private record Publication(String disease,int year,String batch,String scope) {}
  private record Scope(String disease,String type,String code,String dataset) {}
}
