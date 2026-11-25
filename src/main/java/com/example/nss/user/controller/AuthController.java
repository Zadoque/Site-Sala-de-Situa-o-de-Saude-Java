package com.example.nss.user.controller;

import com.example.nss.user.dto.mapper.AuthMapper;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.FirstAccessRequest;
import com.example.nss.user.dto.request.LoginRequest;
import com.example.nss.user.dto.request.PasswordResetCompleteRequest;
import com.example.nss.user.dto.request.PasswordResetRequest;
import com.example.nss.user.dto.request.StepUpRequest;
import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.entity.FirstAccessCommand;
import com.example.nss.user.entity.PasswordResetCommand;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.CustomUserDetailsService;
import com.example.nss.user.security.EmailNormalizer;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.service.AuthRateLimiter;
import com.example.nss.user.service.RefreshSessionService;
import com.example.nss.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

  private final UserService userService;
  private final AuthenticationManager authenticationManager;
  private final JwtService jwtService;
  private final CustomUserDetailsService userDetailsService;
  private final UserMapper userMapper;
  private final AuthMapper authMapper;

  @Value("${jwt.expiration:900000}")
  private long accessExpiration;

  @Value("${api.auth.refresh-cookie-name:nss_refresh}")
  private String refreshCookieName;

  @Value("${api.auth.refresh-expiration:604800000}")
  private long refreshExpiration;

  @Value("${api.auth.secure-cookie:false}")
  private boolean secureCookie;

  private final com.example.nss.user.service.FirstAccessService firstAccessService;
  private final RefreshSessionService refreshSessions;
  private final AuthRateLimiter rateLimiter;
  private final CookieCsrfTokenRepository csrfTokenRepository;

  @PostMapping("/first-access")
  public ResponseEntity<Void> firstAccess(@Valid @RequestBody FirstAccessRequest request) {
    rateLimiter.registerFirstAccessAttempt();
    firstAccessService.complete(
        new FirstAccessCommand(
            request.email(), request.name(), request.password(), request.token()));
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/first-access")
  public ResponseEntity<FirstAccessDetailsResponse> firstAccessDetails(@RequestParam String token) {
    return ResponseEntity.ok(
        authMapper.toFirstAccessDetailsResponse(firstAccessService.firstAccessEmail(token)));
  }

  @PostMapping("/password-reset/request")
  public ResponseEntity<Void> requestPasswordReset(
      @Valid @RequestBody PasswordResetRequest request) {
    rateLimiter.registerPasswordResetRequest(request.email());
    userService.requestPasswordReset(request.email());
    return ResponseEntity.accepted().build();
  }

  @PostMapping("/password-reset/complete")
  public ResponseEntity<Void> completePasswordReset(
      @Valid @RequestBody PasswordResetCompleteRequest request) {
    rateLimiter.registerPasswordResetCompletion();
    firstAccessService.completePasswordReset(
        new PasswordResetCommand(request.email(), request.password(), request.token()));
    return ResponseEntity.noContent().build();
  }

  @org.springframework.web.bind.annotation.GetMapping("/csrf")
  public ResponseEntity<Void> csrf(HttpServletRequest request, HttpServletResponse response) {
    CsrfToken token = csrfTokenRepository.loadToken(request);
    if (token == null) {
      token = csrfTokenRepository.generateToken(request);
      csrfTokenRepository.saveToken(token, request, response);
    }
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/login")
  public ResponseEntity<LoginResponse> login(
      @Valid @RequestBody LoginRequest request, HttpServletResponse response) {
    rateLimiter.registerLoginAttempt(request.email());
    String normalizedEmail = EmailNormalizer.normalize(request.email());
    Authentication authenticationRequest =
        new UsernamePasswordAuthenticationToken(normalizedEmail, request.password());

    Authentication authenticationResult;
    try {
      authenticationResult = authenticationManager.authenticate(authenticationRequest);
    } catch (AuthenticationException exception) {
      throw exception;
    }

    if (!(authenticationResult.getPrincipal()
        instanceof com.example.nss.user.security.VersionedUserDetails userDetails)) {
      throw new AuthenticationServiceException("A autenticação não retornou um usuário válido");
    }

    com.example.nss.user.entity.User entity = userService.entityById(userDetails.accountId());
    if (!entity.isAtivo()
        || entity.getPassword() == null
        || !java.util.Objects.equals(entity.getAccountVersion(), userDetails.accountVersion())
        || com.example.nss.user.security.VersionedUserDetails.revision(entity)
            != userDetails.accountRevision()) {
      throw new org.springframework.security.authentication.BadCredentialsException(
          "Conta inválida");
    }
    String refresh =
        request.replaceExistingSession()
            ? refreshSessions.issue(entity, true)
            : refreshSessions.issue(entity);
    String generation = refreshSessions.currentGeneration(entity.getId());
    String token =
        generation == null
            ? jwtService.generateToken(entity)
            : jwtService.generateToken(entity, generation);
    addRefreshCookie(response, refresh);
    UserResponse user = userMapper.toResponse(entity);
    return ResponseEntity.ok(
        authMapper.toLoginResponse(token, accessExpiration / 1000, user, permissions(userDetails)));
  }

  @PostMapping("/refresh")
  public ResponseEntity<LoginResponse> refresh(
      HttpServletRequest request, HttpServletResponse response) {
    rateLimiter.registerRefreshAttempt();
    String token = cookie(request);
    RefreshSessionService.Rotation rotation = refreshSessions.rotateWithToken(token);
    UserDetails userDetails = userDetailsService.loadUserById(rotation.user().getId());
    String generation = refreshSessions.currentGeneration(rotation.user().getId());
    String access =
        generation == null
            ? jwtService.generateToken(rotation.user())
            : jwtService.generateToken(rotation.user(), generation);
    addRefreshCookie(response, rotation.rawToken());
    return ResponseEntity.ok(
        authMapper.toLoginResponse(
            access,
            accessExpiration / 1000,
            userMapper.toResponse(rotation.user()),
            permissions(userDetails)));
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
    String token = cookie(request);
    refreshSessions.revoke(token);
    clearRefreshCookie(response);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/step-up")
  public ResponseEntity<StepUpResponse> stepUp(
      @Valid @RequestBody StepUpRequest input, Authentication authentication) {
    User user = userService.entityByEmail(authentication.getName());
    authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(user.getEmail(), input.currentPassword()));
    return ResponseEntity.ok(authMapper.toStepUpResponse(jwtService.generateStepUpProof(user)));
  }

  private String cookie(HttpServletRequest request) {
    if (request.getCookies() == null) return null;
    for (jakarta.servlet.http.Cookie c : request.getCookies())
      if (refreshCookieName.equals(c.getName())) return c.getValue();
    return null;
  }

  private java.util.List<String> permissions(UserDetails details) {
    var permissions = new java.util.ArrayList<String>();
    if (details.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
      permissions.add("USER_MANAGEMENT");
    }
    if (details.getAuthorities().stream()
        .anyMatch(
            a ->
                "ROLE_ADMIN".equals(a.getAuthority())
                    || "ROLE_REPRESENTANTE_MUNICIPAL".equals(a.getAuthority()))) {
      permissions.add("MUNICIPAL_UPLOAD");
    }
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

  private boolean hasAutomaticMapAccess(
      org.springframework.security.core.GrantedAuthority authority) {
    return java.util.Set.of(
            "ROLE_ADMIN",
            "ROLE_CHEFE_GERAL",
            "ROLE_ADMINISTRADOR",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_ANALISTA_DADOS",
            "ROLE_ESCRITOR_CHEFE")
        .contains(authority.getAuthority());
  }

  private void addRefreshCookie(HttpServletResponse response, String token) {
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(refreshCookieName, token)
            .httpOnly(true)
            .secure(secureCookie)
            .sameSite("Strict")
            .path("/api/v1/auth")
            .maxAge(Duration.ofMillis(refreshExpiration))
            .build()
            .toString());
  }

  private void clearRefreshCookie(HttpServletResponse response) {
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(refreshCookieName, "")
            .httpOnly(true)
            .secure(secureCookie)
            .sameSite("Strict")
            .path("/api/v1/auth")
            .maxAge(Duration.ZERO)
            .build()
            .toString());
  }
}
