package com.example.nss.cms.service;

import com.example.nss.cms.dto.PostInput;
import com.example.nss.cms.dto.PostResponse;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.audit.service.AuditWriteService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.nss.shared.service.CacheEpochService;
import com.example.nss.shared.security.RequestIdFilter;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
@RequiredArgsConstructor
public class CmsPostService {
  private static final Pattern UNSAFE_MARKUP = Pattern.compile(
      "(?is)<\\s*/?\\s*(script|iframe|object|embed|style|link|meta)\\b|on[a-z]+\\s*=|\\bjavascript\\s*:|\\bdata\\s*:\\s*text/html");

  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;
  private final CacheEpochService cacheEpochs;
  private final AuditWriteService auditWriter;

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
    audit(actor, "CMS_POST_CREATED", revisionId, "DRAFT", sha256(body), null, null);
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
    auditRevision(actor, "CMS_POST_SUBMITTED", postId, "IN_REVIEW", null);
    return find(postId);
  }

  @Transactional
  public PostResponse edit(UUID postId, long version, PostInput input, String principal, boolean chief) {
    validateContent(input.content());
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    String body = input.content().toString();
    var published = jdbc.query("SELECT p.slug, r.content_sha256 FROM cms.posts p JOIN cms.post_revisions r ON r.id=p.current_published_revision_id WHERE p.id=? AND p.version=? "
          + "AND p.current_draft_revision_id IS NULL AND p.current_published_revision_id IS NOT NULL",
          (rs, row) -> new String[] {rs.getString("slug"), rs.getString("content_sha256")}, postId, version);
    if (!published.isEmpty()) {
      if (!chief) {
        recordDeniedSafely(actor, "CMS_POST_CORRECTION_DENIED", postId, "apenas Escritor-Chefe corrige publicação");
        throw new org.springframework.security.access.AccessDeniedException("apenas Escritor-Chefe corrige publicação");
      }
      if (!slug.equals(published.getFirst()[0])) {
        recordDeniedSafely(actor, "CMS_POST_SLUG_CHANGE_DENIED", postId, "slug da publicação não pode ser alterado durante a correção");
        throw new IllegalArgumentException("slug da publicação não pode ser alterado durante a correção");
      }
      int locked = jdbc.update("UPDATE cms.posts SET updated_at=updated_at WHERE id=? AND version=? "
          + "AND current_draft_revision_id IS NULL AND current_published_revision_id IS NOT NULL", postId, version);
      if (locked != 1) throw new CmsVersionConflictException();
      UUID revisionId = UUID.randomUUID();
      Integer revisionNumber = jdbc.queryForObject("SELECT COALESCE(MAX(revision_number),0)+1 FROM cms.post_revisions WHERE post_id=?", Integer.class, postId);
      jdbc.update("INSERT INTO cms.post_revisions(id, post_id, revision_number, title, body_json, content_sha256, state, created_by) "
          + "VALUES (?, ?, ?, ?, ?::jsonb, ?, 'DRAFT', ?)", revisionId, postId, revisionNumber, input.title().trim(), body, sha256(body), actor);
      jdbc.update("UPDATE cms.posts SET title=?, current_draft_revision_id=?, version=version+1, updated_at=now() WHERE id=? AND version=?",
          input.title().trim(), revisionId, postId, version);
      audit(actor, "CMS_POST_CORRECTION_DRAFT", revisionId, "DRAFT", sha256(body), null, published.getFirst()[1]);
      return find(postId);
    }
    int changed = jdbc.update("UPDATE cms.post_revisions r SET title=?, body_json=?::jsonb, content_sha256=?, version=r.version+1 "
        + "FROM cms.posts p WHERE p.id=? AND p.version=? AND r.id=p.current_draft_revision_id "
        + "AND r.state IN ('DRAFT','CHANGES_REQUESTED') AND (? OR r.created_by=?)", input.title().trim(), body, sha256(body),
        postId, version, chief, actor);
    if (changed != 1) throw new CmsVersionConflictException();
    jdbc.update("UPDATE cms.posts SET title=?, slug=?, version=version+1, updated_at=now() WHERE id=? AND version=?",
        input.title().trim(), slug, postId, version);
    auditRevision(actor, "CMS_POST_EDITED", postId, "DRAFT", null);
    return find(postId);
  }

  private void recordDeniedSafely(long actor, String event, UUID resourceId, String reason) {
    try {
      auditWriter.recordDenied(actor, event, resourceId, reason);
    } catch (RuntimeException ignored) {
      // A auditoria não pode alterar a resposta de autorização do recurso protegido.
    }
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
    String previousChecksum = "PUBLISHED".equals(state)
        ? jdbc.query("SELECT r.content_sha256 FROM cms.post_revisions r WHERE r.post_id=? AND r.state='PUBLISHED'",
            (rs, row) -> rs.getString(1), postId).stream().findFirst().orElse(null)
        : null;
    if ("PUBLISHED".equals(state)) {
      jdbc.update("UPDATE cms.post_revisions SET state='SUPERSEDED' WHERE post_id=? AND state='PUBLISHED'", postId);
      jdbc.update("UPDATE cms.post_revisions SET state='PUBLISHED', reviewed_by=?, published_by=?, reviewed_at=now(), published_at=now(), reason=?, version=version+1 WHERE id=?", actor, actor, reason, revision);
      jdbc.update("UPDATE cms.posts SET current_published_revision_id=?, current_draft_revision_id=NULL, version=version+1, updated_at=now() WHERE id=? AND version=?", revision, postId, version);
      cacheEpochs.bump("posts");
    } else {
      jdbc.update("UPDATE cms.post_revisions SET state=?, reviewed_by=?, reviewed_at=now(), reason=?, version=version+1 WHERE id=?", state, actor, reason, revision);
      jdbc.update("UPDATE cms.posts SET version=version+1, updated_at=now() WHERE id=? AND version=?", postId, version);
    }
    String currentChecksum = jdbc.queryForObject("SELECT content_sha256 FROM cms.post_revisions WHERE id=?", String.class, revision);
    audit(actor, "CMS_POST_REVIEWED", revision, state, currentChecksum, reason, previousChecksum);
    return find(postId);
  }

  @Transactional
  public PostResponse unpublish(UUID postId, long version, String reason, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    UUID revision = jdbc.queryForObject("SELECT current_published_revision_id FROM cms.posts WHERE id=? AND version=?", UUID.class, postId, version);
    int changed = jdbc.update("UPDATE cms.post_revisions r SET state='UNPUBLISHED', reviewed_by=?, reviewed_at=now(), reason=?, version=r.version+1 "
        + "FROM cms.posts p WHERE p.id=? AND p.version=? AND r.id=p.current_published_revision_id AND r.state='PUBLISHED'", actor, reason, postId, version);
    if (changed != 1) throw new CmsVersionConflictException();
    jdbc.update("UPDATE cms.posts SET current_published_revision_id=NULL, version=version+1, updated_at=now() WHERE id=? AND version=?", postId, version);
    cacheEpochs.bump("posts");
    audit(actor, "CMS_POST_UNPUBLISHED", revision, "UNPUBLISHED", null, reason, null);
    return find(postId);
  }

  private void auditRevision(long actor, String event, UUID postId, String state, String reason) {
    var row = jdbc.queryForObject("SELECT r.id, r.content_sha256 FROM cms.posts p JOIN cms.post_revisions r ON r.id=p.current_draft_revision_id WHERE p.id=?",
        (rs, index) -> new Object[] {rs.getObject(1, UUID.class), rs.getString(2)}, postId);
    audit(actor, event, (UUID) row[0], state, (String) row[1], reason, null);
  }

  private void audit(long actor, String event, UUID revision, String state, String checksum, String reason, String previousChecksum) {
    HttpServletRequest request = currentRequest();
    UUID requestId = requestId(request);
    String requestIdValue = requestIdValue(request);
    String origin = request == null ? null : request.getHeader("Origin");
    jdbc.update("INSERT INTO audit.user_activity_events(actor_user_id,event_code,result,role_snapshot,resource_type,resource_id,request_id,metadata) "
        + "VALUES (?,?,'SUCCESS',?, 'CMS_POST_REVISION',?, ?, jsonb_build_object('state',CAST(? AS text),'contentSha256',CAST(? AS text),'previousContentSha256',CAST(? AS text),'reason',CAST(? AS text),'origin',CAST(? AS text),'requestId',CAST(? AS text)))",
        actor, event, roleSnapshot(actor), revision.toString(), requestId, state, checksum, previousChecksum, reason, origin, requestIdValue);
  }

  private HttpServletRequest currentRequest() {
    var attributes = RequestContextHolder.getRequestAttributes();
    return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
  }

  private UUID requestId(HttpServletRequest request) {
    if (request == null) return null;
    Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
    try { return value == null ? null : UUID.fromString(value.toString()); }
    catch (IllegalArgumentException ignored) { return null; }
  }

  private String requestIdValue(HttpServletRequest request) {
    if (request == null) return null;
    Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
    return value == null ? null : value.toString();
  }

  private String roleSnapshot(long actor) {
    return jdbc.queryForObject("SELECT string_agg(r.code, ',' ORDER BY r.code) FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE'", String.class, actor);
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
