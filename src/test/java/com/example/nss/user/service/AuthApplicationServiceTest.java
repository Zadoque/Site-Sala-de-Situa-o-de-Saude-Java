package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.user.dto.mapper.AuthMapper;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.LoginRequest;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.CustomUserDetailsService;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.security.VersionedUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthApplicationServiceTest {
  @Mock UserService users;
  @Mock AuthenticationManager authenticationManager;
  @Mock JwtService jwtService;
  @Mock CustomUserDetailsService userDetailsService;
  @Mock UserMapper userMapper;
  @Spy AuthMapper authMapper = Mappers.getMapper(AuthMapper.class);
  @Mock FirstAccessService firstAccessService;
  @Mock RefreshSessionService refreshSessions;
  @Mock AuthRateLimiter rateLimiter;
  @Mock Authentication authentication;
  @InjectMocks AuthApplicationService service;

  @BeforeEach
  void setAccessTokenLifetime() {
    ReflectionTestUtils.setField(service, "accessExpiration", 900_000L);
  }

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void currentUserDerivesIdentityAndPermissionsFromSecurityContext() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken(
                "ana@example.com",
                null,
                java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    User user = user(1L, 0L);
    when(users.getByEmail("ana@example.com")).thenReturn(user);
    when(userMapper.toResponse(user))
        .thenReturn(new UserResponse(7L, "Ana", "ana@example.com", true));

    var response = service.currentUser();

    assertEquals("ana@example.com", response.email());
    assertEquals("Ana", response.name());
    assertEquals(
        java.util.List.of(
            "USER_MANAGEMENT", "MUNICIPAL_UPLOAD", "map.human.view", "map.animal.view"),
        response.permissions());
  }

  @Test
  void currentUserRejectsDirectCallWithoutAuthenticatedContextBeforeLookup() {
    SecurityContextHolder.clearContext();

    assertThrows(AccessDeniedException.class, service::currentUser);

    verify(users, never()).getByEmail(any());
  }

  @Test
  void derivesDisplayedPermissionsFromTheSameAuthorityPolicyUsedByLogin() {
    var authorities =
        java.util.List.of(
            new org.springframework.security.core.authority.SimpleGrantedAuthority(
                "ROLE_ADMINISTRADOR"),
            new org.springframework.security.core.authority.SimpleGrantedAuthority(
                "ROLE_REPRESENTANTE_MUNICIPAL"),
            new org.springframework.security.core.authority.SimpleGrantedAuthority(
                "PERM_veterinary.notification.read"));

    assertEquals(
        java.util.List.of(
            "USER_MANAGEMENT",
            "MUNICIPAL_UPLOAD",
            "map.human.view",
            "map.animal.view",
            "veterinary.notification.read"),
        service.permissions(authorities));
  }

  @Test
  void chiefReceivesTheManagementPermissionAllowedByTheAccessRequestContract() {
    var authorities =
        java.util.List.of(
            new org.springframework.security.core.authority.SimpleGrantedAuthority(
                "ROLE_CHEFE_GERAL"));

    assertTrue(service.permissions(authorities).contains("USER_MANAGEMENT"));
  }

  @Test
  void loginNormalizesEmailChecksVersionsAndIssuesSession() {
    User user = user(1L, 2L);
    VersionedUserDetails details =
        new VersionedUserDetails(
            user, java.util.List.of("CHEFE_GERAL"), java.util.List.of("map.human.view"));
    when(authentication.getPrincipal()).thenReturn(details);
    when(authenticationManager.authenticate(any())).thenReturn(authentication);
    when(users.entityById(7L)).thenReturn(user);
    when(refreshSessions.issue(user)).thenReturn("refresh-token");
    when(refreshSessions.currentGeneration(7L)).thenReturn("generation-1");
    when(jwtService.generateToken(user, "generation-1")).thenReturn("access-token");
    when(userMapper.toResponse(user))
        .thenReturn(new UserResponse(7L, "Ana", "ana@example.com", true));

    var result = service.login(new LoginRequest("  Ana@Example.COM ", "secret"));

    var request = org.mockito.ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
    verify(authenticationManager).authenticate(request.capture());
    assertEquals("ana@example.com", request.getValue().getPrincipal());
    assertEquals("refresh-token", result.refreshToken());
    assertEquals("access-token", result.response().accessToken());
    assertEquals(900, result.response().expiresIn());
    assertTrue(result.response().permissions().contains("map.human.view"));
    verify(rateLimiter).registerLoginAttempt("  Ana@Example.COM ");
  }

  @Test
  void rejectsAccountVersionMismatchBeforeIssuingSession() {
    User authenticatedUser = user(1L, 0L);
    User currentUser = user(2L, 0L);
    when(authentication.getPrincipal()).thenReturn(new VersionedUserDetails(authenticatedUser));
    when(authenticationManager.authenticate(any())).thenReturn(authentication);
    when(users.entityById(7L)).thenReturn(currentUser);

    assertThrows(
        BadCredentialsException.class,
        () -> service.login(new LoginRequest("ana@example.com", "secret")));
    verify(refreshSessions, never()).issue(any(User.class));
  }

  @Test
  void rejectsAuthorizationVersionMismatchBeforeIssuingSession() {
    User authenticatedUser = user(1L, 0L);
    User currentUser = user(1L, 1L);
    when(authentication.getPrincipal()).thenReturn(new VersionedUserDetails(authenticatedUser));
    when(authenticationManager.authenticate(any())).thenReturn(authentication);
    when(users.entityById(7L)).thenReturn(currentUser);

    assertThrows(
        BadCredentialsException.class,
        () -> service.login(new LoginRequest("ana@example.com", "secret")));
    verify(refreshSessions, never()).issue(any(User.class));
  }

  @Test
  void rejectsAuthenticationWithoutVersionedPrincipal() {
    when(authentication.getPrincipal()).thenReturn("unexpected");
    when(authenticationManager.authenticate(any())).thenReturn(authentication);

    assertThrows(
        AuthenticationServiceException.class,
        () -> service.login(new LoginRequest("ana@example.com", "secret")));
    verify(users, never()).entityByEmail(any());
    verify(refreshSessions, never()).issue(any(User.class));
  }

  @Test
  void preservesFailedLoginRateLimitAndAuthenticationFailure() {
    var failure = new BadCredentialsException("invalid");
    when(authenticationManager.authenticate(any())).thenThrow(failure);

    assertThrows(
        BadCredentialsException.class,
        () -> service.login(new LoginRequest("ana@example.com", "wrong")));
    verify(rateLimiter).registerLoginAttempt("ana@example.com");
  }

  @Test
  void refreshRotatesSessionAndIssuesAnAccessToken() {
    User user = user(1L, 0L);
    var details = new VersionedUserDetails(user);
    when(refreshSessions.rotateWithToken("old-token"))
        .thenReturn(new RefreshSessionService.Rotation(user, "new-token"));
    when(userDetailsService.loadUserById(7L)).thenReturn(details);
    when(refreshSessions.currentGeneration(7L)).thenReturn("generation-2");
    when(jwtService.generateToken(user, "generation-2")).thenReturn("new-access-token");
    when(userMapper.toResponse(user))
        .thenReturn(new UserResponse(7L, "Ana", "ana@example.com", true));

    var result = service.refresh("old-token");

    assertEquals("new-token", result.refreshToken());
    assertEquals("new-access-token", result.response().accessToken());
    verify(rateLimiter).registerRefreshAttempt();
  }

  @Test
  void stepUpReauthenticatesAndLogoutRevokesTheProvidedRefreshToken() {
    User user = user(1L, 0L);
    when(users.entityByEmail("ana@example.com")).thenReturn(user);
    when(refreshSessions.currentGeneration(7L)).thenReturn("generation-1");
    when(jwtService.generateStepUpProof(user, "generation-1")).thenReturn("step-up-proof");

    assertEquals("step-up-proof", service.stepUp("ana@example.com", "current-password").proof());
    verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));

    service.logout("refresh-token");
    verify(refreshSessions).revoke("refresh-token");
  }

  private User user(long accountVersion, long authorizationVersion) {
    User user = new User();
    user.setId(7L);
    user.setEmail("ana@example.com");
    user.setPassword("encoded");
    user.setAtivo(true);
    user.setAccountVersion(accountVersion);
    user.setAuthorizationVersion(authorizationVersion);
    return user;
  }
}
