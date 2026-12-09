package com.example.nss.veterinary.security;

import com.example.nss.shared.repository.GrantScopeRepository;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** Applies animal analytics RBAC and grant scope. */
@Service
@RequiredArgsConstructor
public class AnimalAnalyticsAuthorization {
  private static final List<String> BROAD_ROLES =
      List.of(
          "ROLE_ADMINISTRADOR",
          "ROLE_CHEFE_GERAL",
          "ROLE_ANALISTA_DADOS",
          "ROLE_AGENTE_EPIDEMIOLOGICO",
          "ROLE_ESCRITOR_CHEFE");

  private final GrantScopeRepository repository;

  @Value("${nss.public.veterinary-analytics-enabled:false}")
  private boolean publicEnabled;

  public boolean publicEnabled() {
    return publicEnabled;
  }

  public boolean isPublicOrAllowed(Authentication authentication) {
    return publicEnabled && authentication instanceof AnonymousAuthenticationToken;
  }

  public void requireAnimal(Authentication authentication) {
    if (hasBroadRole(authentication)) return;
    long userId = accountId(authentication);
    List<String> scopes = repository.activeScopes(userId, "map.animal.view");
    if (scopes.stream().noneMatch(":"::equals)) {
      throw new AccessDeniedException(
          "O grant animal possui escopo incompatível com esta consulta");
    }
  }

  public boolean isAllowed(Authentication authentication) {
    requireAnimal(authentication);
    return true;
  }

  private boolean hasBroadRole(Authentication authentication) {
    return authentication.getAuthorities().stream()
        .map(authority -> authority.getAuthority())
        .anyMatch(BROAD_ROLES::contains);
  }

  private long accountId(Authentication authentication) {
    if (authentication.getPrincipal() instanceof AuthenticatedPrincipal principal)
      return principal.accountId();
    throw new AccessDeniedException("Sessão sem identidade verificável");
  }
}
