package com.example.nss.cms.service;

import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.cms.dto.request.PostRequest;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.cms.repository.CmsPostRepository;
import com.example.nss.shared.audit.RequestAuditContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsPostAuthoringService {
  private final CmsPostRepository repository;
  private final CmsPostQueryService query;
  private final AuditEventRecorder auditWriter;
  private final CmsAuditSupport audit;

  @Transactional
  public PostResponse create(PostRequest input, RequestAuditContext auditContext) {
    Authentication authentication =
        CmsEditorialPolicy.requireRole("ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    EditorialContentValidator.validateContent(input);
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    Long actor = repository.actorId(authentication.getName());
    UUID postId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    String body = input.content().toString();
    String checksum = sha256(body);
    repository.createPost(postId, slug, actor, input.title().trim());
    repository.createDraft(
        revisionId,
        postId,
        input.title().trim(),
        clean(input.summary()),
        clean(input.subtitle()),
        input.coverAssetId(),
        input.creditMode().name(),
        body,
        checksum,
        actor);
    repository.setCurrentDraft(postId, revisionId);
    auditWriter.recordCmsSuccess(
        actor, "CMS_POST_CREATED", revisionId, "DRAFT", checksum, null, null, auditContext);
    return query.find(postId);
  }

  @Transactional
  public PostResponse edit(
      UUID postId, long version, PostRequest input, RequestAuditContext auditContext) {
    Authentication authentication =
        CmsEditorialPolicy.requireRole("ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    boolean chief = CmsEditorialPolicy.hasRole(authentication, "ROLE_ESCRITOR_CHEFE");
    EditorialContentValidator.validateContent(input);
    Long actor = repository.actorId(authentication.getName());
    String slug = normalizeSlug(input.slug() == null ? input.title() : input.slug());
    String body = input.content().toString();
    var published = repository.publishedForEdit(postId, version);
    if (!published.isEmpty()) {
      if (!chief) {
        audit.recordDeniedSafely(
            actor,
            "CMS_POST_CORRECTION_DENIED",
            postId,
            "apenas Escritor-Chefe corrige publicação",
            auditContext);
        throw new org.springframework.security.access.AccessDeniedException(
            "apenas Escritor-Chefe corrige publicação");
      }
      if (!slug.equals(published.getFirst().slug())) {
        audit.recordDeniedSafely(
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
          revisionId,
          postId,
          revisionNumber,
          input.title().trim(),
          clean(input.summary()),
          clean(input.subtitle()),
          input.coverAssetId(),
          input.creditMode().name(),
          body,
          checksum,
          actor);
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
      return query.find(postId);
    }
    int changed =
        repository.updateDraftRevision(
            postId,
            version,
            input.title().trim(),
            clean(input.summary()),
            clean(input.subtitle()),
            input.coverAssetId(),
            input.creditMode().name(),
            body,
            sha256(body),
            chief,
            actor);
    if (changed != 1) throw new CmsVersionConflictException();
    repository.updatePostMetadata(postId, version, input.title().trim(), slug);
    audit.auditRevision(actor, "CMS_POST_EDITED", postId, "DRAFT", null, auditContext);
    return query.find(postId);
  }

  private String clean(String value) {
    return value == null || value.isBlank() ? null : value.trim();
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
