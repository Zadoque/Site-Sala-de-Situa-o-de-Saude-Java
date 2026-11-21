package com.example.nss.cms.repository;

import com.example.nss.cms.dto.PublicPostResponse;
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
    return jdbc.queryForObject(
        "SELECT COUNT(*) FROM cms.posts p JOIN cms.post_revisions r "
            + "ON r.id = p.current_published_revision_id "
            + "WHERE r.state = 'PUBLISHED' AND (CAST(? AS text) IS NULL OR to_tsvector('portuguese', r.title || ' ' || r.body_json::text) "
            + "@@ websearch_to_tsquery('portuguese', CAST(? AS text)))",
        Long.class, query, query);
  }

  public List<PublicPostResponse> page(String query, int limit, int offset) {
    return jdbc.query(
        "SELECT p.id, p.slug, r.title, r.body_json::text AS body, r.published_at "
            + "FROM cms.posts p JOIN cms.post_revisions r "
            + "ON r.id = p.current_published_revision_id "
            + "WHERE r.state = 'PUBLISHED' AND (CAST(? AS text) IS NULL OR to_tsvector('portuguese', r.title || ' ' || r.body_json::text) "
            + "@@ websearch_to_tsquery('portuguese', CAST(? AS text))) "
            + "ORDER BY r.published_at DESC, p.id DESC LIMIT ? OFFSET ?",
        (rs, row) ->
            new PublicPostResponse(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getObject("published_at", java.time.OffsetDateTime.class)),
        query, query, limit, offset);
  }

  public PublicPostResponse bySlug(String slug) {
    return jdbc.queryForObject(
        "SELECT p.id, p.slug, r.title, r.body_json::text AS body, r.published_at "
            + "FROM cms.posts p JOIN cms.post_revisions r "
            + "ON r.id = p.current_published_revision_id "
            + "WHERE p.slug = ? AND r.state = 'PUBLISHED'",
        (rs, row) ->
            new PublicPostResponse(
                rs.getObject("id", UUID.class),
                rs.getString("slug"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getObject("published_at", java.time.OffsetDateTime.class)),
        slug);
  }
}
