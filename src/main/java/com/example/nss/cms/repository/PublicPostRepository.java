package com.example.nss.cms.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PublicPostRepository {
  private final JdbcTemplate jdbc;

  public PublicPostRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public long count(String query) {
    return count(query, null, null);
  }

  public long count(String query, OffsetDateTime publishedFrom, OffsetDateTime publishedThrough) {
    return jdbc.queryForObject(
        "SELECT COUNT(*) FROM cms.posts p JOIN cms.post_revisions r "
            + "ON r.id = p.current_published_revision_id "
            + "WHERE r.state = 'PUBLISHED' AND (CAST(? AS text) IS NULL OR to_tsvector('portuguese', r.title || ' ' || r.body_json::text) "
            + "@@ websearch_to_tsquery('portuguese', CAST(? AS text))) AND (CAST(? AS timestamptz) IS NULL OR r.published_at >= ?) AND (CAST(? AS timestamptz) IS NULL OR r.published_at < ?)",
        Long.class,
        query,
        query,
        publishedFrom,
        publishedFrom,
        publishedThrough,
        publishedThrough);
  }

  public List<PublicPostRow> page(String query, int limit, long offset) {
    return page(query, limit, offset, null, null);
  }

  public List<PublicPostRow> page(
      String query,
      int limit,
      long offset,
      OffsetDateTime publishedFrom,
      OffsetDateTime publishedThrough) {
    return jdbc.query(
        "SELECT p.id, p.slug, r.title, r.summary, r.subtitle, r.cover_asset_id, r.body_json::text AS body, r.published_at "
            + "FROM cms.posts p JOIN cms.post_revisions r "
            + "ON r.id = p.current_published_revision_id "
            + "WHERE r.state = 'PUBLISHED' AND (CAST(? AS text) IS NULL OR to_tsvector('portuguese', r.title || ' ' || r.body_json::text) "
            + "@@ websearch_to_tsquery('portuguese', CAST(? AS text))) AND (CAST(? AS timestamptz) IS NULL OR r.published_at >= ?) AND (CAST(? AS timestamptz) IS NULL OR r.published_at < ?) "
            + "ORDER BY r.published_at DESC, p.id DESC LIMIT ? OFFSET ?",
        (rs, row) ->
            new PublicPostRow(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getString("subtitle"),
                rs.getObject("cover_asset_id", UUID.class),
                rs.getString("body"),
                rs.getObject("published_at", java.time.OffsetDateTime.class)),
        query,
        query,
        publishedFrom,
        publishedFrom,
        publishedThrough,
        publishedThrough,
        limit,
        offset);
  }

  public PublicPostRow bySlug(String slug) {
    return jdbc.queryForObject(
        "SELECT p.id, p.slug, r.title, r.summary, r.subtitle, r.cover_asset_id, r.body_json::text AS body, r.published_at "
            + "FROM cms.posts p JOIN cms.post_revisions r "
            + "ON r.id = p.current_published_revision_id "
            + "WHERE p.slug = ? AND r.state = 'PUBLISHED'",
        (rs, row) ->
            new PublicPostRow(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getString("subtitle"),
                rs.getObject("cover_asset_id", UUID.class),
                rs.getString("body"),
                rs.getObject("published_at", java.time.OffsetDateTime.class)),
        slug);
  }
}
