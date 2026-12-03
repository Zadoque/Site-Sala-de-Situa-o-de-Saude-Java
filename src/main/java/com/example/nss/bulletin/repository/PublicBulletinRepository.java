package com.example.nss.bulletin.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PublicBulletinRepository {
  private final JdbcTemplate jdbc;

  public PublicBulletinRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public long count() {
    return count(null, null, null);
  }

  public long count(String query, OffsetDateTime publishedFrom, OffsetDateTime publishedThrough) {
    return jdbc.queryForObject(
        "SELECT count(*) FROM bulletins.issues i JOIN bulletins.revisions r ON r.id=i.current_published_revision_id AND r.state='PUBLISHED' WHERE (CAST(? AS text) IS NULL OR to_tsvector('portuguese', i.disease_code || ' ' || i.competence || ' ' || i.scope_code || ' ' || i.source_dataset || ' ' || r.snapshot_json::text) @@ websearch_to_tsquery('portuguese', CAST(? AS text))) AND (CAST(? AS timestamptz) IS NULL OR r.approved_at >= ?) AND (CAST(? AS timestamptz) IS NULL OR r.approved_at < ?)",
        Long.class,
        query,
        query,
        publishedFrom,
        publishedFrom,
        publishedThrough,
        publishedThrough);
  }

  public List<PublicBulletinRow> page(int limit, long offset) {
    return page(null, limit, offset, null, null);
  }

  public List<PublicBulletinRow> page(
      String query,
      int limit,
      long offset,
      OffsetDateTime publishedFrom,
      OffsetDateTime publishedThrough) {
    return jdbc.query(
        "SELECT i.id,i.disease_code,i.competence,i.scope_code,r.state,r.source_fingerprint,i.source_dataset,i.created_at,i.version "
            + "FROM bulletins.issues i JOIN bulletins.revisions r ON r.id=i.current_published_revision_id AND r.state='PUBLISHED' "
            + "WHERE (CAST(? AS text) IS NULL OR to_tsvector('portuguese', i.disease_code || ' ' || i.competence || ' ' || i.scope_code || ' ' || i.source_dataset || ' ' || r.snapshot_json::text) @@ websearch_to_tsquery('portuguese', CAST(? AS text))) AND (CAST(? AS timestamptz) IS NULL OR r.approved_at >= ?) AND (CAST(? AS timestamptz) IS NULL OR r.approved_at < ?) "
            + "ORDER BY i.competence DESC,i.id DESC LIMIT ? OFFSET ?",
        (rs, row) -> map(rs),
        query,
        query,
        publishedFrom,
        publishedFrom,
        publishedThrough,
        publishedThrough,
        limit,
        offset);
  }

  public PublicBulletinRow byId(UUID id) {
    return jdbc.queryForObject(
        "SELECT i.id,i.disease_code,i.competence,i.scope_code,r.state,r.source_fingerprint,i.source_dataset,i.created_at,i.version "
            + "FROM bulletins.issues i JOIN bulletins.revisions r ON r.id=i.current_published_revision_id AND r.state='PUBLISHED' WHERE i.id=?",
        (rs, row) -> map(rs),
        id);
  }

  public HtmlData html(UUID id) {
    return jdbc.queryForObject(
        "SELECT i.disease_code,i.competence,i.scope_code,i.source_dataset,r.source_fingerprint,r.snapshot_json::text "
            + "FROM bulletins.issues i JOIN bulletins.revisions r ON r.id=i.current_published_revision_id AND r.state='PUBLISHED' WHERE i.id=?",
        (rs, row) ->
            new HtmlData(
                rs.getString(1),
                rs.getString(2),
                rs.getString(3),
                rs.getString(4),
                rs.getString(5),
                rs.getString(6)),
        id);
  }

  private PublicBulletinRow map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return new PublicBulletinRow(
        rs.getObject("id", UUID.class),
        rs.getString("disease_code"),
        rs.getString("competence"),
        rs.getString("scope_code"),
        rs.getString("state"),
        rs.getString("source_fingerprint"),
        rs.getString("source_dataset"),
        rs.getObject("created_at", java.time.OffsetDateTime.class),
        rs.getLong("version"));
  }

  public record HtmlData(
      String disease,
      String competence,
      String territory,
      String sourceDataset,
      String fingerprint,
      String snapshot) {}
}
