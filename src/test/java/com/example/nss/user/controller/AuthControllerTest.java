package com.example.nss.user.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.user.dto.request.FirstAccessRequest;
import com.example.nss.user.dto.request.LoginRequest;
import com.example.nss.user.dto.request.PasswordResetCompleteRequest;
import com.example.nss.user.dto.request.PasswordResetRequest;
import com.example.nss.user.dto.request.StepUpRequest;
import com.example.nss.user.dto.response.FirstAccessDetailsResponse;
import com.example.nss.user.dto.response.LoginResponse;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.service.AuthApplicationService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {
  @Mock AuthApplicationService authenticationService;
  @Mock CookieCsrfTokenRepository csrfTokenRepository;
  @Mock HttpServletRequest request;
  @Mock HttpServletResponse response;
  @Mock Authentication authentication;
  @InjectMocks AuthController controller;

  @BeforeEach
  void configureRefreshCookie() {
    ReflectionTestUtils.setField(controller, "refreshCookieName", "nss_refresh");
    ReflectionTestUtils.setField(controller, "refreshExpiration", 604_800_000L);
    ReflectionTestUtils.setField(controller, "secureCookie", false);
  }

  @Test
  void loginDelegatesAuthenticationAndWritesRefreshCookie() {
    LoginRequest input = new LoginRequest("ana@example.com", "secret");
    LoginResponse login =
        new LoginResponse("access", 900, new UserResponse(7L, "Ana", "ana@example.com", true));
    when(authenticationService.login(input))
        .thenReturn(new AuthApplicationService.AuthenticatedSession(login, "refresh"));

    var result = controller.login(input, response);

    assertEquals(login, result.getBody());
    var cookie = org.mockito.ArgumentCaptor.forClass(String.class);
    verify(response).addHeader(org.mockito.ArgumentMatchers.eq("Set-Cookie"), cookie.capture());
    org.junit.jupiter.api.Assertions.assertTrue(cookie.getValue().contains("nss_refresh=refresh"));
    verify(authenticationService).login(input);
  }

  @Test
  void refreshReadsCookieDelegatesAndWritesRotatedCookie() {
    LoginResponse login =
        new LoginResponse("access", 900, new UserResponse(7L, "Ana", "ana@example.com", true));
    when(request.getCookies()).thenReturn(new Cookie[] {new Cookie("nss_refresh", "old-refresh")});
    when(authenticationService.refresh("old-refresh"))
        .thenReturn(new AuthApplicationService.AuthenticatedSession(login, "new-refresh"));

    var result = controller.refresh(request, response);

    assertEquals(login, result.getBody());
    verify(authenticationService).refresh("old-refresh");
  }

  @Test
  void logoutDelegatesRevocationAndClearsCookie() {
    when(request.getCookies()).thenReturn(new Cookie[] {new Cookie("nss_refresh", "refresh")});

    controller.logout(request, response);

    verify(authenticationService).logout("refresh");
    var cookie = ArgumentCaptor.forClass(String.class);
    verify(response).addHeader(org.mockito.ArgumentMatchers.eq("Set-Cookie"), cookie.capture());
    org.junit.jupiter.api.Assertions.assertTrue(cookie.getValue().contains("Max-Age=0"));
  }

  @Test
  void stepUpDelegatesAuthenticatedIdentityAndPassword() {
    when(authentication.getName()).thenReturn("ana@example.com");
    when(authenticationService.stepUp("ana@example.com", "password"))
        .thenReturn(new com.example.nss.user.dto.response.StepUpResponse("proof", 300));

    var result = controller.stepUp(new StepUpRequest("password"), authentication);

    assertEquals("proof", result.getBody().proof());
  }

  @Test
  void firstAccessAndPasswordResetDelegateRequestContracts() {
    var firstAccess =
        new FirstAccessRequest("ana@example.com", "Ana", "long-password-123", "invite");
    var resetRequest = new PasswordResetRequest("ana@example.com");
    var resetComplete =
        new PasswordResetCompleteRequest("ana@example.com", "reset-token", "long-password-123");
    when(authenticationService.firstAccessDetails("invite"))
        .thenReturn(new FirstAccessDetailsResponse("ana@example.com"));

    assertEquals("ana@example.com", controller.firstAccessDetails("invite").getBody().email());
    assertEquals(204, controller.firstAccess(firstAccess).getStatusCode().value());
    assertEquals(202, controller.requestPasswordReset(resetRequest).getStatusCode().value());
    assertEquals(204, controller.completePasswordReset(resetComplete).getStatusCode().value());
    verify(authenticationService).firstAccess(firstAccess);
    verify(authenticationService).requestPasswordReset(resetRequest);
    verify(authenticationService).completePasswordReset(resetComplete);
  }
}
