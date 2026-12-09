package com.example.nss.municipal.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.municipal.repository.MunicipalUploadRepository;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class MunicipalUploadAuthorizationTest {
  private final MunicipalUploadRepository repository = mock(MunicipalUploadRepository.class);
  private final MunicipalUploadAuthorization authorization =
      new MunicipalUploadAuthorization(repository);

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void broadRolesReceiveBroadReadScope() {
    when(repository.findUserId("analyst@nss.test")).thenReturn(12L);

    var scope =
        readScope(
            new TestingAuthenticationToken(
                "analyst@nss.test", null, "ROLE_REPRESENTANTE_MUNICIPAL", "ROLE_ANALISTA_DADOS"));

    assertEquals(new MunicipalUploadAuthorization.Scope(12L, true), scope);
  }

  @Test
  void municipalRepresentativeDoesNotReceiveBroadReadScope() {
    when(repository.findUserId("rep@nss.test")).thenReturn(13L);

    var scope =
        readScope(
            new TestingAuthenticationToken("rep@nss.test", null, "ROLE_REPRESENTANTE_MUNICIPAL"));

    assertEquals(new MunicipalUploadAuthorization.Scope(13L, false), scope);
  }

  @Test
  void anonymousOrUnauthorizedPrincipalsAreDeniedBeforeLookup() {
    var anonymous =
        new AnonymousAuthenticationToken(
            "test", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR")));
    assertFalse(authorization.canRead(anonymous));
    SecurityContextHolder.getContext().setAuthentication(anonymous);
    assertThrows(AccessDeniedException.class, authorization::requireReviewerAccess);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("rep@nss.test", null, "ROLE_ANALISTA_DADOS"));
    assertThrows(
        AccessDeniedException.class, () -> authorization.requireMunicipalMember("3304557"));
    verify(repository, never()).findUserId("anonymousUser");
    verify(repository, never()).findUserId("rep@nss.test");
  }

  private MunicipalUploadAuthorization.Scope readScope(Authentication authentication) {
    SecurityContextHolder.getContext().setAuthentication(authentication);
    return authorization.requireReadScope();
  }
}
