package com.example.nss.integration;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import com.example.nss.user.security.JwtService;
import com.example.nss.user.service.RefreshSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JwtAuthenticationIntegrationIT {
  @Autowired MockMvc mockMvc;
  @Autowired JwtService jwtService;
  @Autowired UserRepository users;
  @Autowired RefreshSessionService refreshSessions;
  @Autowired JdbcTemplate jdbc;

  @BeforeEach
  void clearRoleFixtures() {
    jdbc.update("DELETE FROM identity.user_roles");
  }

  @Test
  void exposesLivenessAndReadinessProbesWithoutAuthentication() throws Exception {
    mockMvc
        .perform(get("/actuator/health/liveness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));

    mockMvc
        .perform(get("/actuator/health/readiness"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));
  }

  @Test
  void acceptsAValidJwtForAnAdminEndpoint() throws Exception {
    String email = "jwt-admin@nss.test";
    User user = persistUser(email, AccountType.ADMIN, true);
    String token = accessToken(user);

    mockMvc
        .perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());
  }

  @Test
  void rejectsAnInvalidJwtAsAnonymous() throws Exception {
    mockMvc
        .perform(get("/api/v1/admin/users").header("Authorization", "Bearer invalid-token"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void authenticatesAUserButStillDeniesTheAdminEndpoint() throws Exception {
    String email = "jwt-user@nss.test";
    User user = persistUser(email, AccountType.USER, true);
    String token = accessToken(user);

    mockMvc
        .perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
        .andExpect(status().isForbidden());
  }

  @Test
  void rejectsTokenIssuedBeforeAccountWasDisabledAndReactivated() throws Exception {
    User user = persistUser("jwt-reactivated@nss.test", AccountType.USER, true);
    Long issuedAccountVersion = user.getAccountVersion();
    String token = accessToken(user);
    user.setAtivo(false);
    user = users.saveAndFlush(user);
    user.setAtivo(true);
    user = users.saveAndFlush(user);
    org.junit.jupiter.api.Assertions.assertNotEquals(
        issuedAccountVersion, user.getAccountVersion());

    mockMvc
        .perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/users/me").header("Authorization", "Bearer " + accessToken(user)))
        .andExpect(status().isOk());
  }

  @Test
  void rejectsAValidJwtForADisabledUser() throws Exception {
    String email = "jwt-disabled@nss.test";
    User user = persistUser(email, AccountType.USER, false);
    String token = jwtService.generateToken(user, "disabled-test-session");

    mockMvc
        .perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void doesNotReuseAnOldTokenWhenTheEmailIsAssignedToANewUser() throws Exception {
    String email = "reused-email@nss.test";
    User previousUser = persistUser(email, AccountType.USER, true);
    String token = accessToken(previousUser);

    users.delete(previousUser);
    users.flush();
    User replacementUser = persistUser(email, AccountType.USER, true);

    org.junit.jupiter.api.Assertions.assertNotEquals(previousUser.getId(), replacementUser.getId());
    mockMvc
        .perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isUnauthorized());
  }

  private String accessToken(User user) {
    refreshSessions.issue(user, true);
    return jwtService.generateToken(user, refreshSessions.currentGeneration(user.getId()));
  }

  private User persistUser(String email, AccountType accountType, boolean active) {
    User user = new User();
    user.setEmail(email);
    user.setPassword("encoded-password");
    user.setAccountType(accountType);
    user.setAtivo(active);
    User saved = users.saveAndFlush(user);
    if (accountType == AccountType.ADMIN) {
      jdbc.update(
          "INSERT INTO identity.roles(code,name) SELECT 'ADMINISTRADOR','Administrador' WHERE NOT EXISTS (SELECT 1 FROM identity.roles WHERE code='ADMINISTRADOR')");
      jdbc.update(
          "INSERT INTO identity.user_roles(user_id,role_id,status) SELECT ?,id,'ACTIVE' FROM identity.roles WHERE code='ADMINISTRADOR' AND NOT EXISTS (SELECT 1 FROM identity.user_roles WHERE user_id=? AND role_id=identity.roles.id)",
          saved.getId(),
          saved.getId());
    }
    assertNotNull(saved.getId());
    return saved;
  }
}
