package com.example.nss.municipal.security;

import com.example.nss.municipal.repository.MunicipalUploadRepository;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Enforces municipal upload roles and membership at the use-case boundary. */
@Component
@RequiredArgsConstructor
public class MunicipalUploadAuthorization {
  private static final List<String> READ_ROLES =
      List.of(
          "ROLE_ADMINISTRADOR",
          "ROLE_CHEFE_GERAL",
          "ROLE_ANALISTA_DADOS",
          "ROLE_REPRESENTANTE_MUNICIPAL");
  private static final List<String> BROAD_ROLES =
      List.of("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_ANALISTA_DADOS");
  private static final List<String> REVIEW_ROLES =
      List.of("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_ANALISTA_DADOS");

  private final MunicipalUploadRepository repository;

  public boolean canRead(Authentication authentication) {
    return authenticated(authentication) && hasAnyRole(authentication, READ_ROLES);
  }

  public boolean canUpload(Authentication authentication) {
    return authenticated(authentication)
        && hasAnyRole(
            authentication, List.of("ROLE_ADMINISTRADOR", "ROLE_REPRESENTANTE_MUNICIPAL"));
  }

  public boolean canReview(Authentication authentication) {
    return authenticated(authentication) && hasAnyRole(authentication, REVIEW_ROLES);
  }

  public Scope requireReadScope() {
    Authentication authentication = currentAuthentication();
    if (!canRead(authentication)) throw denied();
    return new Scope(actorId(authentication), hasAnyRole(authentication, BROAD_ROLES));
  }

  public long requireMunicipalMember(String municipality) {
    Authentication authentication = currentAuthentication();
    if (!canUpload(authentication)) throw denied();
    long actor = actorId(authentication);
    if (!repository.isActiveMember(actor, municipality))
      throw new AccessDeniedException("Vínculo municipal ativo necessário");
    return actor;
  }

  public long requireReviewer() {
    Authentication authentication = currentAuthentication();
    requireReviewerAccess(authentication);
    return actorId(authentication);
  }

  public void requireReviewerAccess() {
    requireReviewerAccess(currentAuthentication());
  }

  public String principalName() {
    return currentAuthentication().getName();
  }

  private Authentication currentAuthentication() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!authenticated(authentication)) throw denied();
    return authentication;
  }

  private void requireReviewerAccess(Authentication authentication) {
    if (!canReview(authentication)) throw denied();
  }

  private long actorId(Authentication authentication) {
    if (authentication.getPrincipal() instanceof AuthenticatedPrincipal principal)
      return principal.accountId();
    return repository.findUserId(authentication.getName());
  }

  private boolean authenticated(Authentication authentication) {
    return authentication != null
        && authentication.isAuthenticated()
        && !(authentication.getPrincipal() instanceof String principal
            && "anonymousUser".equals(principal));
  }

  private boolean hasAnyRole(Authentication authentication, List<String> roles) {
    return authentication.getAuthorities().stream()
        .map(authority -> authority.getAuthority())
        .anyMatch(roles::contains);
  }

  private AccessDeniedException denied() {
    return new AccessDeniedException("Sem permissão para operação de upload municipal");
  }

  public record Scope(long actorId, boolean broad) {}
}
