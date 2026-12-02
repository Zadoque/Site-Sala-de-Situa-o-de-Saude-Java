package com.example.nss.cms.service;

import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.cms.dto.mapper.PostMapper;
import com.example.nss.cms.dto.request.PostRequest;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.cms.repository.CmsPostRepository;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.service.CacheEpochService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class CmsPostService {
  private static final Pattern UNSAFE_MARKUP =
      Pattern.compile(
          "(?is)<\\s*/?\\s*(script|iframe|object|embed|style|link|meta)\\b|on[a-z]+\\s*=|\\bjavascript\\s*:|\\bdata\\s*:\\s*text/html");

  private final CmsPostRepository repository;
  private final PostMapper mapper;
  private final CacheEpochService cacheEpochs;
  private final AuditEventRecorder auditWriter;

  @Transactional
  public PostResponse create(PostRequest input, RequestAuditContext auditContext) {
    Authentication authentication =
        requireRole("ROLE_ADMIN", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    validateContent(input.content());
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    Long actor = repository.actorId(authentication.getName());
    UUID postId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    String body = input.content().toString();
    String checksum = sha256(body);
    repository.createPost(postId, slug, actor, input.title().trim());
    repository.createDraft(revisionId, postId, input.title().trim(), body, checksum, actor);
    repository.setCurrentDraft(postId, revisionId);
    auditWriter.recordCmsSuccess(
        actor, "CMS_POST_CREATED", revisionId, "DRAFT", checksum, null, null, auditContext);
    return find(postId);
  }

  @Transactional
  public PostResponse submit(UUID postId, long version, RequestAuditContext auditContext) {
    Authentication authentication =
        requireRole("ROLE_ADMIN", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    Long actor = repository.actorId(authentication.getName());
    int changed = repository.submitDraft(postId, version, actor);
    if (changed != 1) throw new CmsVersionConflictException();
    repository.incrementVersion(postId, version);
    auditRevision(actor, "CMS_POST_SUBMITTED", postId, "IN_REVIEW", null, auditContext);
    return find(postId);
  }

  @Transactional
  public PostResponse edit(
      UUID postId, long version, PostRequest input, RequestAuditContext auditContext) {
    Authentication authentication = requireRole("ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    boolean chief = hasRole(authentication, "ROLE_ESCRITOR_CHEFE");
    validateContent(input.content());
    Long actor = repository.actorId(authentication.getName());
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    String body = input.content().toString();
    var published = repository.publishedForEdit(postId, version);
    if (!published.isEmpty()) {
      if (!chief) {
        recordDeniedSafely(
            actor,
            "CMS_POST_CORRECTION_DENIED",
            postId,
            "apenas Escritor-Chefe corrige publicação",
            auditContext);
        throw new org.springframework.security.access.AccessDeniedException(
            "apenas Escritor-Chefe corrige publicação");
      }
      if (!slug.equals(published.getFirst().slug())) {
        recordDeniedSafely(
            actor,
            "CMS_POST_SLUG_CHANGE_DENIED",
            postId,
            "slug da publicação não pode ser alterado durante a correção",
            auditContext);
        throw new IllegalArgumentException(
            "slug da publicação não pode ser alterado durante a correção");
      }
      int locked = repository.lockPublishedForCorrection(postId, version);
      if (locked != 1) throw new CmsVersionConflictException();
      UUID revisionId = UUID.randomUUID();
      Integer revisionNumber = repository.nextRevisionNumber(postId);
      String checksum = sha256(body);
      repository.createCorrectionDraft(
          revisionId, postId, revisionNumber, input.title().trim(), body, checksum, actor);
      repository.updateCorrectionPost(postId, revisionId, input.title().trim(), version);
      auditWriter.recordCmsSuccess(
          actor,
          "CMS_POST_CORRECTION_DRAFT",
          revisionId,
          "DRAFT",
          checksum,
          null,
          published.getFirst().checksum(),
          auditContext);
      return find(postId);
    }
    int changed =
        repository.updateDraftRevision(
            postId, version, input.title().trim(), body, sha256(body), chief, actor);
    if (changed != 1) throw new CmsVersionConflictException();
    repository.updatePostMetadata(postId, version, input.title().trim(), slug);
    auditRevision(actor, "CMS_POST_EDITED", postId, "DRAFT", null, auditContext);
    return find(postId);
  }

  private void recordDeniedSafely(
      long actor, String event, UUID resourceId, String reason, RequestAuditContext auditContext) {
    try {
      auditWriter.recordDenied(actor, event, resourceId, reason, auditContext);
    } catch (RuntimeException ignored) {
      // A auditoria não pode alterar a resposta de autorização do recurso protegido.
    }
  }

  @Transactional
  public PostResponse review(
      UUID postId, long version, String decision, String reason, RequestAuditContext auditContext) {
    Authentication authentication = requireRole("ROLE_ADMIN", "ROLE_ESCRITOR_CHEFE");
    Long actor = repository.actorId(authentication.getName());
    String normalized = decision == null ? "" : decision.trim().toUpperCase(Locale.ROOT);
    if (!java.util.Set.of("REQUEST_CHANGES", "REJECT", "PUBLISH").contains(normalized)) {
      throw new IllegalArgumentException("decisão editorial inválida");
    }
    var rows = repository.findInReview(postId, version);
    if (rows.isEmpty()) throw new CmsVersionConflictException();
    UUID revision = rows.getFirst();
    String state =
        switch (normalized) {
          case "REQUEST_CHANGES" -> "CHANGES_REQUESTED";
          case "REJECT" -> "REJECTED";
          default -> "PUBLISHED";
        };
    String previousChecksum =
        "PUBLISHED".equals(state) ? repository.previousPublishedChecksum(postId) : null;
    if ("PUBLISHED".equals(state)) {
      repository.supersedePublished(postId);
      repository.publishRevision(revision, actor, reason);
      if (repository.publishPost(postId, revision, version) != 1)
        throw new CmsVersionConflictException();
      cacheEpochs.bump("posts");
    } else {
      repository.updateRevisionDecision(revision, state, actor, reason);
      if (repository.updatePostVersion(postId, version) != 1)
        throw new CmsVersionConflictException();
    }
    String currentChecksum = repository.revisionChecksum(revision);
    auditWriter.recordCmsSuccess(
        actor,
        "CMS_POST_REVIEWED",
        revision,
        state,
        currentChecksum,
        reason,
        previousChecksum,
        auditContext);
    return find(postId);
  }

  @Transactional
  public PostResponse unpublish(
      UUID postId, long version, String reason, RequestAuditContext auditContext) {
    Authentication authentication = requireRole("ROLE_ADMIN", "ROLE_ESCRITOR_CHEFE");
    Long actor = repository.actorId(authentication.getName());
    UUID revision = repository.currentPublishedRevision(postId, version);
    int changed = repository.unpublishRevision(postId, revision, version, actor, reason);
    if (changed != 1) throw new CmsVersionConflictException();
    if (repository.clearPublished(postId, version) != 1) throw new CmsVersionConflictException();
    cacheEpochs.bump("posts");
    auditWriter.recordCmsSuccess(
        actor, "CMS_POST_UNPUBLISHED", revision, "UNPUBLISHED", null, reason, null, auditContext);
    return find(postId);
  }

  private void auditRevision(
      long actor,
      String event,
      UUID postId,
      String state,
      String reason,
      RequestAuditContext auditContext) {
    var row = repository.currentDraftAudit(postId);
    auditWriter.recordCmsSuccess(
        actor, event, row.id(), state, row.checksum(), reason, null, auditContext);
  }

  private PostResponse find(UUID id) {
    return mapper.toResponse(repository.find(id));
  }

  private Authentication requireRole(String... roles) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken
        || !hasRole(authentication, roles))
      throw new org.springframework.security.access.AccessDeniedException(
          "Papel editorial obrigatório");
    return authentication;
  }

  private boolean hasRole(Authentication authentication, String... roles) {
    Set<String> required = Set.of(roles);
    return authentication.getAuthorities().stream()
        .anyMatch(authority -> required.contains(authority.getAuthority()));
  }

  private void validateContent(JsonNode content) {
    validateEditorialContent(content);
  }

  static void validateEditorialContent(JsonNode content) {
    if (content == null
        || content.path("schemaVersion").asInt(-1) != 1
        || !"doc".equals(content.path("type").asText())
        || !content.path("content").isArray()
        || containsUnsafeMarkup(content)) {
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
    String slug =
        raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    if (slug.isBlank() || slug.length() > 150) throw new IllegalArgumentException("slug inválido");
    return slug;
  }

  private String sha256(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException("SHA-256 indisponível", e);
    }
  }
}
