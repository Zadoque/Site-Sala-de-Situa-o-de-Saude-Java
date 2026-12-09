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
import com.example.nss.user.dto.response.MeResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.CustomUserDetailsService;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.security.VersionedUserDetails;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Orchestrates authentication use cases; HTTP cookie and response handling stays in the controller.
 */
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

  public FirstAccessDetailsResponse passwordResetDetails(String token) {
    return authMapper.toFirstAccessDetailsResponse(firstAccessService.passwordResetEmail(token));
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
            permissions(details.getAuthorities()));
    return new AuthenticatedSession(response, refreshToken);
  }

  public List<String> permissions(Collection<? extends GrantedAuthority> authorities) {
    var permissions = new ArrayList<String>();
    if (authorities.stream()
        .anyMatch(a -> Set.of("ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL").contains(a.getAuthority())))
      permissions.add("USER_MANAGEMENT");
    if (authorities.stream()
        .map(a -> a.getAuthority())
        .anyMatch(Set.of("ROLE_ADMINISTRADOR", "ROLE_REPRESENTANTE_MUNICIPAL")::contains))
      permissions.add("MUNICIPAL_UPLOAD");
    if (authorities.stream().anyMatch(this::hasAutomaticMapAccess)) {
      permissions.add("map.human.view");
      permissions.add("map.animal.view");
    }
    authorities.stream()
        .map(a -> a.getAuthority())
        .filter(a -> a.startsWith("PERM_"))
        .map(a -> a.substring("PERM_".length()))
        .forEach(permissions::add);
    return permissions;
  }

  public MeResponse currentUser() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken)
      throw new AccessDeniedException("Autenticação obrigatória");
    var user = userMapper.toResponse(users.getByEmail(authentication.getName()));
    return authMapper.toMeResponse(user, permissions(authentication.getAuthorities()));
  }

  private boolean hasAutomaticMapAccess(
      org.springframework.security.core.GrantedAuthority authority) {
    return Set.of(
            "ROLE_ADMINISTRADOR",
            "ROLE_CHEFE_GERAL",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_ANALISTA_DADOS",
            "ROLE_ESCRITOR_CHEFE")
        .contains(authority.getAuthority());
  }

  public record AuthenticatedSession(LoginResponse response, String refreshToken) {}
}
