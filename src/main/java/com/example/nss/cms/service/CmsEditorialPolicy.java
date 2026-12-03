package com.example.nss.cms.service;

import java.util.Set;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

final class CmsEditorialPolicy {
  static Authentication requireRole(String... roles) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken
        || !hasRole(authentication, roles))
      throw new org.springframework.security.access.AccessDeniedException(
          "Papel editorial obrigatório");
    return authentication;
  }

  static boolean hasRole(Authentication authentication, String... roles) {
    Set<String> required = Set.of(roles);
    return authentication.getAuthorities().stream()
        .anyMatch(authority -> required.contains(authority.getAuthority()));
  }
}
