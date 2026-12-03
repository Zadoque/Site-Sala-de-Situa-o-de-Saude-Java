package com.example.nss.audit.security;

import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class AuditAuthorization {
  private static final Set<String> AUDIT_ROLES = Set.of("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL");

  public void requireAuditRole(Authentication authentication) {
    if (authentication == null
        || !authentication.isAuthenticated()
        || !hasAuditRole(authentication)) {
      throw new AccessDeniedException("Acesso à auditoria negado");
    }
  }

  public void requireAuthenticated(Authentication authentication) {
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken) {
      throw new AccessDeniedException("Acesso à atividade negado");
    }
  }

  public long targetActor(Authentication authentication, long ownActor, Long requestedActor) {
    requireAuditRole(authentication);
    if (requestedActor == null || requestedActor == ownActor) return ownActor;
    if (hasRole(authentication, "ROLE_CHEFE_GERAL")) return requestedActor;
    throw new AccessDeniedException("Acesso à auditoria de terceiros negado");
  }

  private boolean hasAuditRole(Authentication authentication) {
    return authentication.getAuthorities().stream()
        .anyMatch(authority -> AUDIT_ROLES.contains(authority.getAuthority()));
  }

  private boolean hasRole(Authentication authentication, String role) {
    return authentication.getAuthorities().stream()
        .anyMatch(authority -> role.equals(authority.getAuthority()));
  }
}
