package com.example.nss.cms.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.cms.repository.CmsAssetReferenceRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CmsAssetReferenceServiceTest {
  @Test
  void cannotAttachAnAssetToAAlreadyPublishedRevision() {
    CmsAssetReferenceRepository repository = mock(CmsAssetReferenceRepository.class);
    when(repository.findActorId("writer@example.com")).thenReturn(7L);
    when(repository.findRevision(org.mockito.ArgumentMatchers.any()))
        .thenReturn(new CmsAssetReferenceRepository.Revision(7L, "PUBLISHED"));

    assertThrows(
        ServiceFailure.class,
        () ->
            new CmsAssetReferenceService(repository)
                .attach(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "alt",
                    null,
                    null,
                    "writer@example.com",
                    false));
  }
}
