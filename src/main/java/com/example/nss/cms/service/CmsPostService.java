package com.example.nss.cms.service;

import com.example.nss.cms.dto.PostInput;
import com.example.nss.cms.dto.PostResponse;
import com.example.nss.cms.exception.CmsVersionConflictException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.nss.shared.service.CacheEpochService;

@Service
@RequiredArgsConstructor
public class CmsPostService {
  private static final Pattern UNSAFE_MARKUP = Pattern.compile(
      "(?is)<\\s*/?\\s*(script|iframe|object|embed|style|link|meta)\\b|on[a-z]+\\s*=|\\bjavascript\\s*:|\\bdata\\s*:\\s*text/html");

  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;
  private final CacheEpochService cacheEpochs;

  @Transactional
  public PostResponse create(PostInput input, String principal) {
    validateContent(input.content());
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    UUID postId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    String body = input.content().toString();
    jdbc.update("INSERT INTO cms.posts(id, slug, created_by, title, version) VALUES (?, ?, ?, ?, 0)",
        postId, slug, actor, input.title().trim());
    jdbc.update("INSERT INTO cms.post_revisions(id, post_id, revision_number, title, body_json, content_sha256, state, created_by) "
        + "VALUES (?, ?, 1, ?, ?::jsonb, ?, 'DRAFT', ?)", revisionId, postId, input.title().trim(), body,
        sha256(body), actor);
    jdbc.update("UPDATE cms.posts SET current_draft_revision_id = ?, version = 1 WHERE id = ?", revisionId, postId);
    return find(postId);
  }

  @Transactional
  public PostResponse submit(UUID postId, long version, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    int changed = jdbc.update("UPDATE cms.post_revisions r SET state='IN_REVIEW', version=r.version+1 "
        + "FROM cms.posts p WHERE r.id=p.current_draft_revision_id AND p.id=? AND p.version=? "
        + "AND r.created_by=? AND r.state IN ('DRAFT','CHANGES_REQUESTED')", postId, version, actor);
    if (changed != 1) throw new CmsVersionConflictException();
    jdbc.update("UPDATE cms.posts SET version=version+1 WHERE id=? AND version=?", postId, version);
    return find(postId);
  }

  @Transactional
  public PostResponse edit(UUID postId, long version, PostInput input, String principal, boolean chief) {
    validateContent(input.content());
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    String body = input.content().toString();
    int changed = jdbc.update("UPDATE cms.post_revisions r SET title=?, body_json=?::jsonb, content_sha256=?, version=r.version+1 "
        + "FROM cms.posts p WHERE p.id=? AND p.version=? AND r.id=p.current_draft_revision_id "
        + "AND r.state IN ('DRAFT','CHANGES_REQUESTED') AND (? OR r.created_by=?)", input.title().trim(), body, sha256(body),
        postId, version, chief, actor);
    if (changed != 1) throw new CmsVersionConflictException();
    jdbc.update("UPDATE cms.posts SET title=?, slug=?, version=version+1, updated_at=now() WHERE id=? AND version=?",
        input.title().trim(), slug, postId, version);
    return find(postId);
  }

  @Transactional
  public PostResponse review(UUID postId, long version, String decision, String reason, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    String normalized = decision == null ? "" : decision.trim().toUpperCase(Locale.ROOT);
    if (!java.util.Set.of("REQUEST_CHANGES", "REJECT", "PUBLISH").contains(normalized)) {
      throw new IllegalArgumentException("decisão editorial inválida");
    }
    var rows = jdbc.query("SELECT r.id FROM cms.posts p JOIN cms.post_revisions r ON r.id=p.current_draft_revision_id "
        + "WHERE p.id=? AND p.version=? AND r.state='IN_REVIEW' FOR UPDATE", (rs, row) -> rs.getObject("id", UUID.class), postId, version);
    if (rows.isEmpty()) throw new CmsVersionConflictException();
    UUID revision = rows.getFirst();
    String state = switch (normalized) { case "REQUEST_CHANGES" -> "CHANGES_REQUESTED"; case "REJECT" -> "REJECTED"; default -> "PUBLISHED"; };
    if ("PUBLISHED".equals(state)) {
      jdbc.update("UPDATE cms.post_revisions SET state='SUPERSEDED' WHERE post_id=? AND state='PUBLISHED'", postId);
      jdbc.update("UPDATE cms.post_revisions SET state='PUBLISHED', reviewed_by=?, published_by=?, reviewed_at=now(), published_at=now(), reason=?, version=version+1 WHERE id=?", actor, actor, reason, revision);
      jdbc.update("UPDATE cms.posts SET current_published_revision_id=?, current_draft_revision_id=NULL, version=version+1, updated_at=now() WHERE id=? AND version=?", revision, postId, version);
      cacheEpochs.bump("posts");
    } else {
      jdbc.update("UPDATE cms.post_revisions SET state=?, reviewed_by=?, reviewed_at=now(), reason=?, version=version+1 WHERE id=?", state, actor, reason, revision);
      jdbc.update("UPDATE cms.posts SET version=version+1, updated_at=now() WHERE id=? AND version=?", postId, version);
    }
    return find(postId);
  }

  @Transactional
  public PostResponse unpublish(UUID postId, long version, String reason, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    int changed = jdbc.update("UPDATE cms.post_revisions r SET state='UNPUBLISHED', reviewed_by=?, reviewed_at=now(), reason=?, version=r.version+1 "
        + "FROM cms.posts p WHERE p.id=? AND p.version=? AND r.id=p.current_published_revision_id AND r.state='PUBLISHED'", actor, reason, postId, version);
    if (changed != 1) throw new CmsVersionConflictException();
    jdbc.update("UPDATE cms.posts SET current_published_revision_id=NULL, version=version+1, updated_at=now() WHERE id=? AND version=?", postId, version);
    cacheEpochs.bump("posts");
    return find(postId);
  }

  private PostResponse find(UUID id) {
    return jdbc.queryForObject("SELECT p.id,p.title,p.slug,r.state,r.published_at,p.version,r.body_json::text body "
        + "FROM cms.posts p JOIN cms.post_revisions r ON r.post_id=p.id "
        + "WHERE p.id=? ORDER BY r.revision_number DESC LIMIT 1", (rs, row) -> new PostResponse(rs.getObject("id", UUID.class), rs.getString("title"),
        rs.getString("slug"), rs.getString("state"), rs.getObject("published_at", java.time.OffsetDateTime.class),
        rs.getLong("version"), parseBody(rs.getString("body"))), id);
  }

  private JsonNode parseBody(String body) {
    try { return objectMapper.readTree(body); }
    catch (Exception e) { throw new IllegalStateException("conteúdo editorial inválido no banco", e); }
  }

  private void validateContent(JsonNode content) {
    validateEditorialContent(content);
  }

  static void validateEditorialContent(JsonNode content) {
    if (content == null || content.path("schemaVersion").asInt(-1) != 1 || !"doc".equals(content.path("type").asText())
        || !content.path("content").isArray() || containsUnsafeMarkup(content)) {
      throw new IllegalArgumentException("conteúdo editorial inválido");
    }
  }

  private static boolean containsUnsafeMarkup(JsonNode node) {
    if (node.isTextual()) return UNSAFE_MARKUP.matcher(node.textValue()).find();
    if (node.isContainer()) {
      for (JsonNode child : node) if (containsUnsafeMarkup(child)) return true;
    }
    return false;
  }

  private String normalizeSlug(String raw) {
    String slug = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    if (slug.isBlank() || slug.length() > 150) throw new IllegalArgumentException("slug inválido");
    return slug;
  }

  private String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) { throw new IllegalStateException("SHA-256 indisponível", e); }
  }
}
