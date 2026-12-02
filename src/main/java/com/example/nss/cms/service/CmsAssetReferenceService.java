package com.example.nss.cms.service;

import com.example.nss.cms.repository.CmsAssetReferenceRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsAssetReferenceService {
  private final CmsAssetReferenceRepository repository;

  @Transactional
  public void attach(
      UUID assetId,
      UUID revisionId,
      String altText,
      String caption,
      String credit,
      String principal,
      boolean chief) {
    Long actor = repository.findActorId(principal);
    CmsAssetReferenceRepository.Revision revision = repository.findRevision(revisionId);
    if (!("DRAFT".equals(revision.state())
            || "IN_REVIEW".equals(revision.state())
            || "CHANGES_REQUESTED".equals(revision.state()))
        || (!chief && revision.createdBy() != actor))
      throw new ServiceFailure(ServiceFailure.Kind.STATE_CONFLICT, "revisão não editável");
    if (!repository.assetExists(assetId)) {
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "mídia não encontrada");
    }
    repository.attach(assetId, revisionId, clean(credit), clean(caption), clean(altText));
  }

  private String clean(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
