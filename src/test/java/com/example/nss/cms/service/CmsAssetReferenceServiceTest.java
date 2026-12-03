package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.cms.repository.CmsAssetReferenceRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class CmsAssetReferenceServiceTest {
  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void cannotAttachAnAssetToAAlreadyPublishedRevision() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("writer@example.com", null, "ROLE_ESCRITOR"));
    CmsAssetReferenceRepository repository = mock(CmsAssetReferenceRepository.class);
    when(repository.findActorId("writer@example.com")).thenReturn(7L);
    when(repository.findRevision(org.mockito.ArgumentMatchers.any()))
        .thenReturn(new CmsAssetReferenceRepository.Revision(7L, "PUBLISHED"));

    assertThrows(
        ServiceFailure.class,
        () ->
            new CmsAssetReferenceService(repository)
                .attach(UUID.randomUUID(), UUID.randomUUID(), "alt", null, null));
  }

  @Test
  void cannotChangeReferencesWhileRevisionIsInReview() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("writer@example.com", null, "ROLE_ESCRITOR"));
    CmsAssetReferenceRepository repository = mock(CmsAssetReferenceRepository.class);
    when(repository.findActorId("writer@example.com")).thenReturn(7L);
    when(repository.findRevision(org.mockito.ArgumentMatchers.any()))
        .thenReturn(new CmsAssetReferenceRepository.Revision(7L, "IN_REVIEW"));

    assertThrows(
        ServiceFailure.class,
        () ->
            new CmsAssetReferenceService(repository)
                .attach(UUID.randomUUID(), UUID.randomUUID(), "alt", "caption", "credit"));
    verify(repository, never()).assetExists(org.mockito.ArgumentMatchers.any());
  }

  @Test
  void writerCannotFakeChiefToAttachAssetToAnotherWritersRevision() {
    UUID assetId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    CmsAssetReferenceRepository repository = mock(CmsAssetReferenceRepository.class);
    when(repository.findActorId("writer@example.com")).thenReturn(7L);
    when(repository.findRevision(revisionId))
        .thenReturn(new CmsAssetReferenceRepository.Revision(8L, "DRAFT"));
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("writer@example.com", null, "ROLE_ESCRITOR"));

    assertThrows(
        ServiceFailure.class,
        () ->
            new CmsAssetReferenceService(repository)
                .attach(assetId, revisionId, "alt", null, null));

    verify(repository, never()).assetExists(assetId);
    verify(repository, never()).attach(assetId, revisionId, null, null, "alt");
  }

  @Test
  void chiefMayAttachToAnotherWritersEditableRevision() {
    UUID assetId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    CmsAssetReferenceRepository repository = mock(CmsAssetReferenceRepository.class);
    when(repository.findActorId("chief@example.com")).thenReturn(9L);
    when(repository.findRevision(revisionId))
        .thenReturn(new CmsAssetReferenceRepository.Revision(7L, "DRAFT"));
    when(repository.assetExists(assetId)).thenReturn(true);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_ESCRITOR_CHEFE"));

    new CmsAssetReferenceService(repository)
        .attach(assetId, revisionId, " alt ", " caption ", " credit ");

    verify(repository).attach(assetId, revisionId, "credit", "caption", "alt");
  }

  @Test
  void limitsDistinctReferencesToTenPerLockedRevision() {
    UUID assetId = UUID.randomUUID();
    UUID revisionId = UUID.randomUUID();
    CmsAssetReferenceRepository repository = mock(CmsAssetReferenceRepository.class);
    when(repository.findActorId("chief@example.com")).thenReturn(9L);
    when(repository.findRevision(revisionId))
        .thenReturn(new CmsAssetReferenceRepository.Revision(7L, "DRAFT"));
    when(repository.assetExists(assetId)).thenReturn(true);
    when(repository.referenced(assetId, revisionId)).thenReturn(false);
    when(repository.referenceCount(revisionId)).thenReturn(10);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("chief@example.com", null, "ROLE_ESCRITOR_CHEFE"));

    assertThrows(
        ServiceFailure.class,
        () ->
            new CmsAssetReferenceService(repository)
                .attach(assetId, revisionId, "alt", "caption", "credit"));
    verify(repository, never()).attach(assetId, revisionId, "credit", "caption", "alt");
  }
}
