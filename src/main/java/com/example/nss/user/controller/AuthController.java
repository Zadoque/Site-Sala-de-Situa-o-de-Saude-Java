package com.example.nss.user.controller;

import com.example.nss.user.dto.request.FirstAccessRequest;
import com.example.nss.user.dto.request.LoginRequest;
import com.example.nss.user.dto.request.PasswordResetCompleteRequest;
import com.example.nss.user.dto.request.PasswordResetRequest;
import com.example.nss.user.dto.request.StepUpRequest;
import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.StepUpResponse;
import com.example.nss.user.service.AuthApplicationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("denyAll()")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

  private final AuthApplicationService authenticationService;

  @Value("${api.auth.refresh-cookie-name:nss_refresh}")
  private String refreshCookieName;

  @Value("${api.auth.refresh-expiration:604800000}")
  private long refreshExpiration;

  @Value("${api.auth.secure-cookie:false}")
  private boolean secureCookie;

  private final CookieCsrfTokenRepository csrfTokenRepository;

  @PreAuthorize("permitAll()")
  @PostMapping("/first-access")
  public ResponseEntity<Void> firstAccess(@Valid @RequestBody FirstAccessRequest request) {
    authenticationService.firstAccess(request);
    return ResponseEntity.noContent().build();
  }

  @PreAuthorize("permitAll()")
  @GetMapping("/first-access")
  public ResponseEntity<FirstAccessDetailsResponse> firstAccessDetails(@RequestParam String token) {
    return ResponseEntity.ok(authenticationService.firstAccessDetails(token));
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/password-reset/request")
  public ResponseEntity<Void> requestPasswordReset(
      @Valid @RequestBody PasswordResetRequest request) {
    authenticationService.requestPasswordReset(request);
    return ResponseEntity.accepted().build();
  }

  @PreAuthorize("permitAll()")
  @GetMapping("/password-reset")
  public ResponseEntity<FirstAccessDetailsResponse> passwordResetDetails(@RequestParam String token) {
    return ResponseEntity.ok(authenticationService.passwordResetDetails(token));
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/password-reset/complete")
  public ResponseEntity<Void> completePasswordReset(
      @Valid @RequestBody PasswordResetCompleteRequest request) {
    authenticationService.completePasswordReset(request);
    return ResponseEntity.noContent().build();
  }

  @org.springframework.web.bind.annotation.GetMapping("/csrf")
  @PreAuthorize("permitAll()")
  public ResponseEntity<Void> csrf(HttpServletRequest request, HttpServletResponse response) {
    CsrfToken token = csrfTokenRepository.loadToken(request);
    if (token == null) {
      token = csrfTokenRepository.generateToken(request);
      csrfTokenRepository.saveToken(token, request, response);
    }
    return ResponseEntity.noContent().build();
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/login")
  public ResponseEntity<LoginResponse> login(
      @Valid @RequestBody LoginRequest request, HttpServletResponse response) {
    var session = authenticationService.login(request);
    addRefreshCookie(response, session.refreshToken());
    return ResponseEntity.ok(session.response());
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/refresh")
  public ResponseEntity<LoginResponse> refresh(
      HttpServletRequest request, HttpServletResponse response) {
    var session = authenticationService.refresh(cookie(request));
    addRefreshCookie(response, session.refreshToken());
    return ResponseEntity.ok(session.response());
  }

  @PreAuthorize("permitAll()")
  @PostMapping("/logout")
  public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
    authenticationService.logout(cookie(request));
    clearRefreshCookie(response);
    return ResponseEntity.noContent().build();
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/step-up")
  public ResponseEntity<StepUpResponse> stepUp(
      @Valid @RequestBody StepUpRequest input, Authentication authentication) {
    return ResponseEntity.ok(
        authenticationService.stepUp(authentication.getName(), input.currentPassword()));
  }

  private String cookie(HttpServletRequest request) {
    if (request.getCookies() == null) return null;
    for (jakarta.servlet.http.Cookie c : request.getCookies())
      if (refreshCookieName.equals(c.getName())) return c.getValue();
    return null;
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
