package com.example.nss.cms.service;

import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.cms.dto.mapper.PostMapper;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.cms.repository.CmsPostRepository;
import com.example.nss.cms.repository.CmsPostRow;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.service.CacheEpochService;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsPostWorkflowService {
  private final CmsPostRepository repository;
  private final PostMapper mapper;
  private final CmsPostQueryService query;
  private final CacheEpochService cacheEpochs;
  private final AuditEventRecorder auditWriter;
  private final CmsAuditSupport audit;

  @Transactional
  public PostResponse submit(UUID postId, long version, RequestAuditContext auditContext) {
    Authentication authentication =
        CmsEditorialPolicy.requireRole("ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    Long actor = repository.actorId(authentication.getName());
    CmsPostRow draft =
        repository
            .draftForSubmit(postId, version, actor)
            .orElseThrow(CmsVersionConflictException::new);
    for (UUID assetId :
        EditorialContentValidator.imageAssetIds(mapper.toResponse(draft).content())) {
      if (!repository.hasAssetReference(draft.revisionId(), assetId))
        throw new IllegalArgumentException("todas as imagens precisam estar vinculadas à revisão");
    }
    int changed = repository.submitDraft(postId, version, actor);
    if (changed != 1) throw new CmsVersionConflictException();
    repository.incrementVersion(postId, version);
    audit.auditRevision(actor, "CMS_POST_SUBMITTED", postId, "IN_REVIEW", null, auditContext);
    return query.find(postId);
  }

  @Transactional
  public PostResponse review(
      UUID postId, long version, String decision, String reason, RequestAuditContext auditContext) {
    Authentication authentication = CmsEditorialPolicy.requireRole("ROLE_ESCRITOR_CHEFE");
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
    return query.find(postId);
  }

  @Transactional
  public PostResponse unpublish(
      UUID postId, long version, String reason, RequestAuditContext auditContext) {
    Authentication authentication = CmsEditorialPolicy.requireRole("ROLE_ESCRITOR_CHEFE");
    Long actor = repository.actorId(authentication.getName());
    UUID revision = repository.currentPublishedRevision(postId, version);
    int changed = repository.unpublishRevision(postId, revision, version, actor, reason);
    if (changed != 1) throw new CmsVersionConflictException();
    if (repository.clearPublished(postId, version) != 1) throw new CmsVersionConflictException();
    cacheEpochs.bump("posts");
    auditWriter.recordCmsSuccess(
        actor, "CMS_POST_UNPUBLISHED", revision, "UNPUBLISHED", null, reason, null, auditContext);
    return query.find(postId);
  }
}
