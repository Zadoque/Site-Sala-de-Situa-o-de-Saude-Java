package com.example.nss.cms.service;

import com.example.nss.cms.repository.CmsAssetReferenceRepository;
import com.example.nss.shared.exception.ServiceFailure;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CmsAssetReferenceService {
  private final CmsAssetReferenceRepository repository;

  @Transactional
  public void attach(UUID assetId, UUID revisionId, String altText, String caption, String credit) {
    Authentication authentication =
        requireRole("ROLE_ADMINISTRADOR", "ROLE_ESCRITOR", "ROLE_ESCRITOR_CHEFE");
    boolean chief = hasRole(authentication, "ROLE_ADMINISTRADOR", "ROLE_ESCRITOR_CHEFE");
    Long actor = repository.findActorId(authentication.getName());
    CmsAssetReferenceRepository.Revision revision = repository.findRevision(revisionId);
    if (!("DRAFT".equals(revision.state()) || "CHANGES_REQUESTED".equals(revision.state()))
        || (!chief && revision.createdBy() != actor))
      throw new ServiceFailure(ServiceFailure.Kind.STATE_CONFLICT, "revisão não editável");
    if (!repository.assetExists(assetId)) {
      throw new ServiceFailure(ServiceFailure.Kind.MISSING_RESOURCE, "mídia não encontrada");
    }
    if (!repository.referenced(assetId, revisionId) && repository.referenceCount(revisionId) >= 10)
      throw new ServiceFailure(
          ServiceFailure.Kind.STATE_CONFLICT, "máximo de dez imagens por revisão");
    repository.attach(assetId, revisionId, clean(credit), clean(caption), clean(altText));
  }

  private String clean(String value) {
    return value == null || value.isBlank() ? null : value.trim();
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
}
