package com.example.nss.institutional.repository;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InstitutionalLegalRepository {
  private final JdbcTemplate jdbc;

  public InstitutionalLegalRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public LegalRevisionRow published(String slug) {
    return jdbc.queryForObject(
        "SELECT document_slug,html,revision_number,published_at FROM institutional.legal_revisions WHERE document_slug=? AND state='PUBLISHED'",
        (rs, row) ->
            new LegalRevisionRow(
                rs.getString(1),
                rs.getString(2),
                rs.getInt(3),
                rs.getObject(4, java.time.OffsetDateTime.class)),
        slug);
  }

  public void lock(String slug) {
    jdbc.queryForObject(
        "SELECT pg_advisory_xact_lock(hashtext(?))", Object.class, "nss.legal." + slug);
  }

  public long userId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }

  public int nextRevision(String slug) {
    return jdbc.queryForObject(
        "SELECT COALESCE(MAX(revision_number),0)+1 FROM institutional.legal_revisions WHERE document_slug=?",
        Integer.class,
        slug);
  }

  public void supersedePublished(String slug) {
    jdbc.update(
        "UPDATE institutional.legal_revisions SET state='SUPERSEDED' WHERE document_slug=? AND state='PUBLISHED'",
        slug);
  }

  public void insert(UUID id, String slug, int revision, String html, String approval, long actor) {
    jdbc.update(
        "INSERT INTO institutional.legal_revisions(id,document_slug,revision_number,html,legal_approval_id,created_by,state) VALUES(?,?,?,?,?,?, 'PUBLISHED')",
        id,
        slug,
        revision,
        html,
        approval,
        actor);
  }
}
