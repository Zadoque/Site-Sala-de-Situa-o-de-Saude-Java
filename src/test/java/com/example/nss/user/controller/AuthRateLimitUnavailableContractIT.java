package com.example.nss.user.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.security.CustomUserDetailsService;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.service.FirstAccessService;
import com.example.nss.user.service.RefreshSessionService;
import com.example.nss.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "api.auth.rate-limit.redis-url=redis://127.0.0.1:6398",
      "api.auth.rate-limit.redis-timeout-ms=50"
    })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthRateLimitUnavailableContractIT {
  @Autowired MockMvc mockMvc;

  @MockitoBean UserService userService;
  @MockitoBean AuthenticationManager authenticationManager;
  @MockitoBean CustomUserDetailsService userDetailsService;
  @MockitoBean JwtService jwtService;
  @MockitoBean FirstAccessService firstAccessService;
  @MockitoBean RefreshSessionService refreshSessions;
  @MockitoBean UserMapper userMapper;

  @Test
  void failsClosedBeforeSensitiveFlowsReachTheirDownstreamServices() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unavailable@nss.test\",\"password\":\"Password123!\"}"))
        .andExpect(status().isServiceUnavailable());
    mockMvc
        .perform(
            post("/api/v1/auth/password-reset/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unavailable@nss.test\"}"))
        .andExpect(status().isServiceUnavailable());
    mockMvc
        .perform(
            post("/api/v1/auth/password-reset/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"unavailable@nss.test\",\"password\":\"Password123!\",\"token\":\"token\"}"))
        .andExpect(status().isServiceUnavailable());
    mockMvc
        .perform(
            post("/api/v1/auth/first-access")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"email\":\"unavailable@nss.test\",\"name\":\"Teste\",\"password\":\"Password123!\",\"token\":\"token\"}"))
        .andExpect(status().isServiceUnavailable());
    mockMvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isServiceUnavailable());
  }
}
