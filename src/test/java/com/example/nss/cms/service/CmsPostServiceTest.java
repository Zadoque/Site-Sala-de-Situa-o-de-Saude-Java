package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.cms.dto.mapper.PostMapper;
import com.example.nss.cms.dto.request.PostRequest;
import com.example.nss.cms.dto.response.PostResponse;
import com.example.nss.cms.entity.CreditMode;
import com.example.nss.cms.exception.CmsPostNotFoundException;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.cms.repository.CmsPostRepository;
import com.example.nss.cms.repository.CmsPostRepository.PublishedPostRow;
import com.example.nss.cms.repository.CmsPostRow;
import com.example.nss.shared.audit.RequestAuditContext;
import com.example.nss.shared.service.CacheEpochService;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

class CmsPostServiceTest {
  private static final RequestAuditContext AUDIT_CONTEXT =
      new RequestAuditContext("request-id", "https://nss.test", "/api/v1/posts");
  private final CmsPostRepository repository = mock(CmsPostRepository.class);
  private final PostMapper mapper = mock(PostMapper.class);
  private final CacheEpochService cacheEpochs = mock(CacheEpochService.class);
  private final AuditEventRecorder auditWriter = mock(AuditEventRecorder.class);
  private final CmsPostQueryService query = new CmsPostQueryService(repository, mapper);
  private final CmsAuditSupport audit = new CmsAuditSupport(repository, auditWriter);
  private final CmsPostAuthoringService authoring =
      new CmsPostAuthoringService(repository, query, auditWriter, audit);
  private final CmsPostWorkflowService workflow =
      new CmsPostWorkflowService(repository, mapper, query, cacheEpochs, auditWriter, audit);
  private final ObjectMapper json = new ObjectMapper();

  @BeforeEach
  void authenticateWriter() {
    authenticate("writer@test", "ROLE_ESCRITOR");
  }

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void createsDraftWithNormalizedSlugAndAudit() throws Exception {
    UUID postId = UUID.randomUUID();
    when(repository.actorId("writer@test")).thenReturn(9L);
    when(repository.find(any())).thenReturn(row(postId, "DRAFT", 1));

    authoring.create(request("New Article", null), AUDIT_CONTEXT);

    verify(repository).createPost(any(), eq("new-article"), eq(9L), eq("New Article"));
    verify(repository)
        .createDraft(
            any(),
            any(),
            eq("New Article"),
            any(),
            any(),
            any(),
            eq("NSS_UENF"),
            any(),
            any(),
            eq(9L));
    verify(repository).setCurrentDraft(any(), any());
    org.mockito.Mockito.verify(auditWriter)
        .recordCmsSuccess(
            eq(9L),
            eq("CMS_POST_CREATED"),
            any(),
            eq("DRAFT"),
            any(),
            org.mockito.ArgumentMatchers.isNull(),
            org.mockito.ArgumentMatchers.isNull(),
            eq(AUDIT_CONTEXT));
  }

  @Test
  void administratorRoleDoesNotGrantEditorialWriteOrReview() throws Exception {
    authenticate("admin@test", "ROLE_ADMINISTRADOR");

    assertThrows(
        AccessDeniedException.class,
        () -> authoring.create(request("New Article", null), AUDIT_CONTEXT));
    assertThrows(
        AccessDeniedException.class, () -> workflow.submit(UUID.randomUUID(), 1, AUDIT_CONTEXT));
    assertThrows(
        AccessDeniedException.class,
        () -> workflow.review(UUID.randomUUID(), 1, "PUBLISH", "reason", AUDIT_CONTEXT));

    verify(repository, never()).actorId(any());
  }

  @Test
  void submitRejectsStaleRevisionBeforeChangingVersion() {
    UUID postId = UUID.randomUUID();
    when(repository.actorId("writer@test")).thenReturn(9L);
    when(repository.submitDraft(postId, 2, 9L)).thenReturn(0);

    assertThrows(
        CmsVersionConflictException.class, () -> workflow.submit(postId, 2, AUDIT_CONTEXT));

    verify(repository, never()).incrementVersion(postId, 2);
  }

  @Test
  void submitRejectsImageWithoutRevisionReference() throws Exception {
    UUID postId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    UUID assetId = UUID.randomUUID();
    when(repository.actorId("writer@test")).thenReturn(9L);
    var draft =
        new CmsPostRow(
            postId,
            "Title",
            "title",
            null,
            null,
            assetId,
            "DRAFT",
            null,
            1,
            revisionId,
            1,
            9L,
            "Writer",
            null,
            null,
            null,
            null,
            "NSS_UENF",
            "{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[{\"type\":\"image\",\"attrs\":{\"assetId\":\""
                + assetId
                + "\",\"label\":\"Label\",\"caption\":\"Caption\",\"alt\":\"Alt\",\"credit\":\"NSS\"}}]}");
    when(repository.draftForSubmit(postId, 1, 9L)).thenReturn(java.util.Optional.of(draft));
    when(mapper.toResponse(draft))
        .thenReturn(
            new PostResponse(
                postId,
                "Title",
                "title",
                null,
                null,
                assetId,
                "DRAFT",
                null,
                1,
                revisionId,
                1,
                9L,
                "Writer",
                null,
                null,
                null,
                null,
                CreditMode.NSS_UENF,
                json.readTree(draft.body())));
    when(repository.hasAssetReference(revisionId, assetId)).thenReturn(false);

    assertThrows(IllegalArgumentException.class, () -> workflow.submit(postId, 1, AUDIT_CONTEXT));

    verify(repository, never()).submitDraft(postId, 1, 9L);
  }

  @Test
  void deniesCorrectionOfPublishedPostToNonChiefEvenIfAuditFails() {
    UUID postId = UUID.randomUUID();
    authenticate("editor@test", "ROLE_ESCRITOR");
    when(repository.actorId("editor@test")).thenReturn(9L);
    when(repository.publishedForEdit(postId, 4))
        .thenReturn(List.of(new PublishedPostRow("slug", "sum")));
    org.mockito.Mockito.doThrow(new IllegalStateException("audit offline"))
        .when(auditWriter)
        .recordDenied(
            9L,
            "CMS_POST_CORRECTION_DENIED",
            postId,
            "apenas Escritor-Chefe corrige publicação",
            AUDIT_CONTEXT);

    assertThrows(
        AccessDeniedException.class,
        () -> authoring.edit(postId, 4, request("Title", "slug"), AUDIT_CONTEXT));

    verify(repository, never()).lockPublishedForCorrection(postId, 4);
  }

  @Test
  void rejectsEditorialDecisionOutsideSupportedSet() {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    when(repository.actorId("editor@test")).thenReturn(9L);

    assertThrows(
        IllegalArgumentException.class,
        () -> workflow.review(postId, 1, "APPROVE", "reason", AUDIT_CONTEXT));

    verify(repository, never()).findInReview(postId, 1);
  }

  @Test
  void pagesOnlyTheWritersOwnPostsAndAppliesRequestedFilters() {
    authenticate("writer@test", "ROLE_ESCRITOR");
    when(repository.actorId("writer@test")).thenReturn(9L);
    when(repository.count("DRAFT", "source", 9L, false)).thenReturn(1L);
    when(repository.page("DRAFT", "source", 2, 20, 9L, false)).thenReturn(List.of());
    when(mapper.toPage(List.of(), 2, 20, 1L))
        .thenReturn(
            new com.example.nss.cms.dto.response.PostPageResponse(List.of(), 2, 20, 1, 1, false));

    var result = query.page("DRAFT", "source", 2, 20);

    org.junit.jupiter.api.Assertions.assertEquals(1, result.totalElements());
    org.junit.jupiter.api.Assertions.assertEquals(1, result.totalPages());
    org.junit.jupiter.api.Assertions.assertFalse(result.hasNext());
    verify(repository).page("DRAFT", "source", 2, 20, 9L, false);
  }

  @Test
  void rejectsUnsupportedPageStateBeforeQuerying() {
    assertThrows(IllegalArgumentException.class, () -> query.page("UNKNOWN", null, 0, 20));
    verify(repository, never()).actorId(any());
  }

  @Test
  void missingOrInaccessiblePostIsNotFound() {
    UUID postId = UUID.randomUUID();
    when(repository.actorId("writer@test")).thenReturn(9L);
    when(repository.findAuthorized(postId, 9L, false)).thenReturn(java.util.Optional.empty());

    assertThrows(CmsPostNotFoundException.class, () -> query.get(postId));
  }

  @Test
  void deniesWriterReviewBeforeReadingEditorialState() {
    UUID postId = UUID.randomUUID();

    assertThrows(
        AccessDeniedException.class,
        () -> workflow.review(postId, 1, "PUBLISH", "reason", AUDIT_CONTEXT));

    verify(repository, never()).actorId(any());
    verify(repository, never()).findInReview(postId, 1);
  }

  @Test
  void rejectsPublishWhenPostVersionChangesAfterRevisionReview() {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    UUID revision = UUID.randomUUID();
    when(repository.actorId("chief@test")).thenReturn(9L);
    when(repository.findInReview(postId, 3)).thenReturn(List.of(revision));
    when(repository.previousPublishedChecksum(postId)).thenReturn("previous");
    when(repository.publishPost(postId, revision, 3)).thenReturn(0);

    assertThrows(
        CmsVersionConflictException.class,
        () -> workflow.review(postId, 3, " publish ", "reason", AUDIT_CONTEXT));

    verify(cacheEpochs, never()).bump("posts");
  }

  @Test
  void requestsChangesAndRecordsEditorialDecision() {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    UUID revision = UUID.randomUUID();
    when(repository.actorId("chief@test")).thenReturn(9L);
    when(repository.findInReview(postId, 3)).thenReturn(List.of(revision));
    when(repository.updatePostVersion(postId, 3)).thenReturn(1);
    when(repository.revisionChecksum(revision)).thenReturn("checksum");
    when(repository.find(postId)).thenReturn(row(postId, "CHANGES_REQUESTED", 4));

    workflow.review(postId, 3, "REQUEST_CHANGES", "clarify source", AUDIT_CONTEXT);

    verify(repository).updateRevisionDecision(revision, "CHANGES_REQUESTED", 9L, "clarify source");
    verify(auditWriter)
        .recordCmsSuccess(
            9L,
            "CMS_POST_REVIEWED",
            revision,
            "CHANGES_REQUESTED",
            "checksum",
            "clarify source",
            null,
            AUDIT_CONTEXT);
    verify(cacheEpochs, never()).bump("posts");
  }

  @Test
  void publishesReviewedRevisionAndBumpsPublicCacheEpoch() {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    UUID revision = UUID.randomUUID();
    when(repository.actorId("chief@test")).thenReturn(9L);
    when(repository.findInReview(postId, 3)).thenReturn(List.of(revision));
    when(repository.previousPublishedChecksum(postId)).thenReturn("old-checksum");
    when(repository.publishPost(postId, revision, 3)).thenReturn(1);
    when(repository.revisionChecksum(revision)).thenReturn("new-checksum");
    when(repository.find(postId)).thenReturn(row(postId, "PUBLISHED", 4));

    workflow.review(postId, 3, "PUBLISH", "approved", AUDIT_CONTEXT);

    verify(repository).supersedePublished(postId);
    verify(repository).publishRevision(revision, 9L, "approved");
    verify(cacheEpochs).bump("posts");
    verify(auditWriter)
        .recordCmsSuccess(
            9L,
            "CMS_POST_REVIEWED",
            revision,
            "PUBLISHED",
            "new-checksum",
            "approved",
            "old-checksum",
            AUDIT_CONTEXT);
  }

  @Test
  void chiefCannotChangeSlugWhenCorrectingPublishedPost() {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    when(repository.actorId("chief@test")).thenReturn(9L);
    when(repository.publishedForEdit(postId, 4))
        .thenReturn(List.of(new PublishedPostRow("original", "sum")));

    assertThrows(
        IllegalArgumentException.class,
        () -> authoring.edit(postId, 4, request("Title", "changed"), AUDIT_CONTEXT));

    verify(repository, never()).lockPublishedForCorrection(postId, 4);
  }

  @Test
  void chiefCreatesCorrectionDraftWithoutChangingPublishedSlug() throws Exception {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    when(repository.actorId("chief@test")).thenReturn(9L);
    when(repository.publishedForEdit(postId, 4))
        .thenReturn(List.of(new PublishedPostRow("same-slug", "published-checksum")));
    when(repository.lockPublishedForCorrection(postId, 4)).thenReturn(1);
    when(repository.nextRevisionNumber(postId)).thenReturn(3);
    when(repository.find(postId)).thenReturn(row(postId, "DRAFT", 5));

    authoring.edit(postId, 4, request("Correction title", "same-slug"), AUDIT_CONTEXT);

    verify(repository)
        .createCorrectionDraft(
            any(),
            eq(postId),
            eq(3),
            eq("Correction title"),
            nullable(String.class),
            nullable(String.class),
            nullable(UUID.class),
            eq("NSS_UENF"),
            anyString(),
            anyString(),
            eq(9L));
    verify(repository).updateCorrectionPost(eq(postId), any(), eq("Correction title"), eq(4L));
    org.mockito.Mockito.verify(auditWriter)
        .recordCmsSuccess(
            eq(9L),
            eq("CMS_POST_CORRECTION_DRAFT"),
            any(),
            eq("DRAFT"),
            anyString(),
            org.mockito.ArgumentMatchers.isNull(),
            eq("published-checksum"),
            eq(AUDIT_CONTEXT));
  }

  @Test
  void editsExistingDraftAndRejectsAStaleDraftVersion() throws Exception {
    UUID postId = UUID.randomUUID();
    when(repository.actorId("writer@test")).thenReturn(9L);
    when(repository.publishedForEdit(postId, 3)).thenReturn(List.of());
    when(repository.updateDraftRevision(
            eq(postId),
            eq(3L),
            eq("Edited title"),
            nullable(String.class),
            nullable(String.class),
            nullable(UUID.class),
            eq("NSS_UENF"),
            anyString(),
            anyString(),
            eq(false),
            eq(9L)))
        .thenReturn(1);
    when(repository.find(postId)).thenReturn(row(postId, "DRAFT", 4));
    when(repository.currentDraftAudit(postId))
        .thenReturn(new CmsPostRepository.RevisionAuditRow(UUID.randomUUID(), "draft-checksum"));

    authoring.edit(postId, 3, request("Edited title", "edited-title"), AUDIT_CONTEXT);
    verify(repository).updatePostMetadata(postId, 3L, "Edited title", "edited-title");

    when(repository.updateDraftRevision(
            eq(postId),
            eq(5L),
            anyString(),
            nullable(String.class),
            nullable(String.class),
            nullable(UUID.class),
            anyString(),
            anyString(),
            anyString(),
            eq(false),
            eq(9L)))
        .thenReturn(0);
    assertThrows(
        CmsVersionConflictException.class,
        () -> authoring.edit(postId, 5, request("Edited title", "edited-title"), AUDIT_CONTEXT));
  }

  private PostRequest request(String title, String slug) throws Exception {
    return new PostRequest(
        title,
        null,
        null,
        json.readTree("{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[]}"),
        slug,
        null,
        CreditMode.NSS_UENF);
  }

  private void authenticate(String email, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority(role))));
  }

  private CmsPostRow row(UUID id, String state, long version) {
    return new CmsPostRow(
        id,
        "Title",
        "title",
        null,
        null,
        null,
        state,
        OffsetDateTime.now(),
        version,
        UUID.randomUUID(),
        1,
        9L,
        "Writer",
        null,
        null,
        null,
        null,
        "NSS_UENF",
        "{}");
  }
}
