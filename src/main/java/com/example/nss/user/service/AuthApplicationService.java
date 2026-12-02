package com.example.nss.user.service;

import com.example.nss.shared.security.EmailNormalizer;
import com.example.nss.shared.security.ratelimit.AuthRateLimiter;
import com.example.nss.user.dto.mapper.AuthMapper;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.FirstAccessRequest;
import com.example.nss.user.dto.request.LoginRequest;
import com.example.nss.user.dto.request.PasswordResetCompleteRequest;
import com.example.nss.user.dto.request.PasswordResetRequest;
import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.CustomUserDetailsService;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.security.VersionedUserDetails;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/** Orchestrates authentication use cases; HTTP cookie and response handling stays in the controller. */
@Service
@RequiredArgsConstructor
public class AuthApplicationService {
  private final UserService users;
  private final AuthenticationManager authenticationManager;
  private final JwtService jwtService;
  private final CustomUserDetailsService userDetailsService;
  private final UserMapper userMapper;
  private final FirstAccessService firstAccessService;
  private final AuthMapper authMapper;
  private final RefreshSessionService refreshSessions;
  private final AuthRateLimiter rateLimiter;

  @Value("${jwt.expiration:900000}")
  private long accessExpiration;

  public AuthenticatedSession login(LoginRequest request) {
    rateLimiter.registerLoginAttempt(request.email());
    String email = EmailNormalizer.normalize(request.email());
    var authentication =
        authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(email, request.password()));
    if (!(authentication.getPrincipal() instanceof VersionedUserDetails details)) {
      throw new AuthenticationServiceException("A autenticação não retornou um usuário válido");
    }

    User user = users.entityById(details.accountId());
    if (!user.isAtivo()
        || user.getPassword() == null
        || !java.util.Objects.equals(user.getAccountVersion(), details.accountVersion())
        || VersionedUserDetails.revision(user) != details.accountRevision()) {
      throw new BadCredentialsException("Conta inválida");
    }

    String refresh =
        request.replaceExistingSession()
            ? refreshSessions.issue(user, true)
            : refreshSessions.issue(user);
    return authenticatedSession(user, details, refresh);
  }

  public void firstAccess(FirstAccessRequest request) {
    rateLimiter.registerFirstAccessAttempt();
    firstAccessService.complete(request);
  }

  public FirstAccessDetailsResponse firstAccessDetails(String token) {
    return authMapper.toFirstAccessDetailsResponse(firstAccessService.firstAccessEmail(token));
  }

  public void requestPasswordReset(PasswordResetRequest request) {
    rateLimiter.registerPasswordResetRequest(request.email());
    users.requestPasswordReset(request.email());
  }

  public void completePasswordReset(PasswordResetCompleteRequest request) {
    rateLimiter.registerPasswordResetCompletion();
    firstAccessService.completePasswordReset(request);
  }

  public AuthenticatedSession refresh(String refreshToken) {
    rateLimiter.registerRefreshAttempt();
    RefreshSessionService.Rotation rotation = refreshSessions.rotateWithToken(refreshToken);
    UserDetails details = userDetailsService.loadUserById(rotation.user().getId());
    return authenticatedSession(rotation.user(), details, rotation.rawToken());
  }

  public void logout(String refreshToken) {
    refreshSessions.revoke(refreshToken);
  }

  public StepUpResponse stepUp(String email, String currentPassword) {
    User user = users.entityByEmail(email);
    authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(user.getEmail(), currentPassword));
    String generation = refreshSessions.currentGeneration(user.getId());
    return authMapper.toStepUpResponse(jwtService.generateStepUpProof(user, generation));
  }

  private AuthenticatedSession authenticatedSession(
      User user, UserDetails details, String refreshToken) {
    String generation = refreshSessions.currentGeneration(user.getId());
    String accessToken = jwtService.generateToken(user, generation);
    LoginResponse response =
        authMapper.toLoginResponse(
            accessToken,
            accessExpiration / 1000,
            userMapper.toResponse(user),
            permissions(details));
    return new AuthenticatedSession(response, refreshToken);
  }

  private List<String> permissions(UserDetails details) {
    var permissions = new ArrayList<String>();
    if (hasAuthority(details, "ROLE_ADMIN")) permissions.add("USER_MANAGEMENT");
    if (hasAnyAuthority(details, "ROLE_ADMIN", "ROLE_REPRESENTANTE_MUNICIPAL"))
      permissions.add("MUNICIPAL_UPLOAD");
    if (details.getAuthorities().stream().anyMatch(this::hasAutomaticMapAccess)) {
      permissions.add("map.human.view");
      permissions.add("map.animal.view");
    }
    details.getAuthorities().stream()
        .map(a -> a.getAuthority())
        .filter(a -> a.startsWith("PERM_"))
        .map(a -> a.substring("PERM_".length()))
        .forEach(permissions::add);
    return permissions;
  }

  private boolean hasAuthority(UserDetails details, String role) {
    return details.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
  }

  private boolean hasAnyAuthority(UserDetails details, String... roles) {
    return details.getAuthorities().stream()
        .map(a -> a.getAuthority())
        .anyMatch(Set.of(roles)::contains);
  }

  private boolean hasAutomaticMapAccess(
      org.springframework.security.core.GrantedAuthority authority) {
    return Set.of(
            "ROLE_ADMIN",
            "ROLE_CHEFE_GERAL",
            "ROLE_ADMINISTRADOR",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_ANALISTA_DADOS",
            "ROLE_ESCRITOR_CHEFE")
        .contains(authority.getAuthority());
  }

  public record AuthenticatedSession(LoginResponse response, String refreshToken) {}
}
