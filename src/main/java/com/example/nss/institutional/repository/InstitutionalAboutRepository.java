package com.example.nss.institutional.repository;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class InstitutionalAboutRepository {
  private final JdbcTemplate jdbc;

  public InstitutionalAboutRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public AboutRevisionRow published() {
    return jdbc.queryForObject(
        "SELECT content_json::text, revision_number FROM institutional.about_revisions WHERE state='PUBLISHED' ORDER BY revision_number DESC LIMIT 1",
        (rs, row) -> new AboutRevisionRow(rs.getString(1), rs.getInt(2)));
  }

  public void lock() {
    jdbc.queryForObject(
        "SELECT pg_advisory_xact_lock(hashtext('nss.institutional.about'))", Object.class);
  }

  public int latestRevision() {
    return jdbc.queryForObject(
        "SELECT COALESCE(MAX(revision_number),0) FROM institutional.about_revisions",
        Integer.class);
  }

  public long userId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, email);
  }

  public void supersedePublished() {
    jdbc.update(
        "UPDATE institutional.about_revisions SET state='SUPERSEDED' WHERE state='PUBLISHED'");
  }

  public void insert(UUID id, int revision, String contentJson, long actor) {
    jdbc.update(
        "INSERT INTO institutional.about_revisions(id, revision_number, content_json, created_by, published_by, published_at, state) VALUES (?, ?, ?::jsonb, ?, ?, now(), 'PUBLISHED')",
        id,
        revision,
        contentJson,
        actor,
        actor);
  }
}
