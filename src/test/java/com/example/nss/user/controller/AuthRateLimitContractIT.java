package com.example.nss.user.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.response.UserResponse;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.CustomUserDetailsService;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.security.VersionedUserDetails;
import com.example.nss.user.service.FirstAccessService;
import com.example.nss.user.service.RefreshSessionService;
import com.example.nss.user.service.UserService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {"api.auth.rate-limit.reset-maximum=2", "api.auth.rate-limit.window-seconds=900"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthRateLimitContractIT {
  @Autowired MockMvc mockMvc;

  @MockitoBean UserService userService;
  @MockitoBean AuthenticationManager authenticationManager;
  @MockitoBean CustomUserDetailsService userDetailsService;
  @MockitoBean JwtService jwtService;
  @MockitoBean FirstAccessService firstAccessService;
  @MockitoBean RefreshSessionService refreshSessions;
  @MockitoBean UserMapper userMapper;

  @Test
  void rateLimitsPasswordResetRequestsThroughTheHttpBoundary() throws Exception {
    String email = "limited-" + UUID.randomUUID() + "@nss.test";
    String body = "{\"email\":\"" + email + "\"}";

    mockMvc
        .perform(
            post("/api/v1/auth/password-reset/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isAccepted());
    mockMvc
        .perform(
            post("/api/v1/auth/password-reset/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isAccepted());
    mockMvc
        .perform(
            post("/api/v1/auth/password-reset/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"));

    verify(userService, org.mockito.Mockito.times(2)).requestPasswordReset(email);
  }

  @Test
  void rateLimitsTwentyRealLoginRequestsAtTheHttpBoundary() throws Exception {
    User user = new User();
    user.setId(71L);
    user.setNome("Teste");
    user.setEmail("login-limit@nss.test");
    user.setPassword("encoded");
    user.setAccountVersion(0L);
    user.setAuthorizationVersion(0L);
    VersionedUserDetails details = new VersionedUserDetails(user);
    when(authenticationManager.authenticate(org.mockito.ArgumentMatchers.any()))
        .thenReturn(
            new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));
    when(userService.entityById(71L)).thenReturn(user);
    when(refreshSessions.issue(user)).thenReturn("refresh-token");
    when(refreshSessions.currentGeneration(71L)).thenReturn("test-session-generation");
    when(jwtService.generateToken(user, "test-session-generation")).thenReturn("access-token");
    when(userMapper.toResponse(user))
        .thenReturn(new UserResponse(71L, "Teste", user.getEmail(), true));

    int accepted = 0;
    int limited = 0;
    for (int attempt = 0; attempt < 20; attempt++) {
      var result =
          mockMvc
              .perform(
                  post("/api/v1/auth/login")
                      .contentType(MediaType.APPLICATION_JSON)
                      .content(
                          "{\"email\":\"login-limit@nss.test\",\"password\":\"Password123!\"}"))
              .andReturn();
      if (result.getResponse().getStatus() == 200) accepted++;
      if (result.getResponse().getStatus() == 429) {
        limited++;
        org.junit.jupiter.api.Assertions.assertNotNull(
            result.getResponse().getHeader("Retry-After"));
      }
    }
    org.junit.jupiter.api.Assertions.assertEquals(5, accepted);
    org.junit.jupiter.api.Assertions.assertEquals(15, limited);
  }
}
