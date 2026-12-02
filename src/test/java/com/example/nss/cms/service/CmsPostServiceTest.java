package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.audit.service.AuditEventRecorder;
import com.example.nss.cms.dto.mapper.PostMapper;
import com.example.nss.cms.dto.request.PostRequest;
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
  private final CmsPostService service =
      new CmsPostService(repository, mapper, cacheEpochs, auditWriter);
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

    service.create(request("New Article", null), AUDIT_CONTEXT);

    verify(repository).createPost(any(), eq("new-article"), eq(9L), eq("New Article"));
    verify(repository).createDraft(any(), any(), eq("New Article"), any(), any(), eq(9L));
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
  void submitRejectsStaleRevisionBeforeChangingVersion() {
    UUID postId = UUID.randomUUID();
    when(repository.actorId("writer@test")).thenReturn(9L);
    when(repository.submitDraft(postId, 2, 9L)).thenReturn(0);

    assertThrows(CmsVersionConflictException.class, () -> service.submit(postId, 2, AUDIT_CONTEXT));

    verify(repository, never()).incrementVersion(postId, 2);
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
        () -> service.edit(postId, 4, request("Title", "slug"), AUDIT_CONTEXT));

    verify(repository, never()).lockPublishedForCorrection(postId, 4);
  }

  @Test
  void rejectsEditorialDecisionOutsideSupportedSet() {
    UUID postId = UUID.randomUUID();
    authenticate("chief@test", "ROLE_ESCRITOR_CHEFE");
    when(repository.actorId("editor@test")).thenReturn(9L);

    assertThrows(
        IllegalArgumentException.class,
        () -> service.review(postId, 1, "APPROVE", "reason", AUDIT_CONTEXT));

    verify(repository, never()).findInReview(postId, 1);
  }

  @Test
  void deniesWriterReviewBeforeReadingEditorialState() {
    UUID postId = UUID.randomUUID();

    assertThrows(
        AccessDeniedException.class,
        () -> service.review(postId, 1, "PUBLISH", "reason", AUDIT_CONTEXT));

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
        () -> service.review(postId, 3, " publish ", "reason", AUDIT_CONTEXT));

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

    service.review(postId, 3, "REQUEST_CHANGES", "clarify source", AUDIT_CONTEXT);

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

    service.review(postId, 3, "PUBLISH", "approved", AUDIT_CONTEXT);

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
        () -> service.edit(postId, 4, request("Title", "changed"), AUDIT_CONTEXT));

    verify(repository, never()).lockPublishedForCorrection(postId, 4);
  }

  private PostRequest request(String title, String slug) throws Exception {
    return new PostRequest(
        title, null, json.readTree("{\"schemaVersion\":1,\"type\":\"doc\",\"content\":[]}"), slug);
  }

  private void authenticate(String email, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                email, null, List.of(new SimpleGrantedAuthority(role))));
  }

  private CmsPostRow row(UUID id, String state, long version) {
    return new CmsPostRow(id, "Title", "title", state, OffsetDateTime.now(), version, "{}");
  }
}
