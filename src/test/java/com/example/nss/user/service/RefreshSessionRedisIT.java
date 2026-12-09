package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.nss.shared.config.DedicatedRedis;
import com.example.nss.shared.exception.AuthStoreUnavailableException;
import com.example.nss.user.entity.User;
import com.example.nss.user.exception.ActiveSessionException;
import com.example.nss.user.repository.UserRepository;
import com.example.nss.user.security.JwtService;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class RefreshSessionRedisIT {
  @Test
  void logoutInvalidatesRotatedSessionAndPasswordChangeInvalidatesSession() throws Exception {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var encoder = new BCryptPasswordEncoder();
      var user = new User();
      user.setId(983412L);
      user.setPassword(encoder.encode("old-password"));
      when(users.findById(user.getId())).thenReturn(Optional.of(user));
      var service = new RefreshSessionService(connection.template(), users);
      ReflectionTestUtils.setField(service, "expirationMillis", 120_000L);
      String old = service.issue(user);
      String next = service.rotateWithToken(old).rawToken();
      service.revoke(old);
      assertThrows(BadCredentialsException.class, () -> service.rotateWithToken(next));
      String current = service.issue(user);
      var changedUser = new User();
      changedUser.setId(user.getId());
      changedUser.setPassword(encoder.encode("new-password"));
      when(users.findById(user.getId())).thenReturn(Optional.of(changedUser));
      assertThrows(BadCredentialsException.class, () -> service.rotateWithToken(current));
      String token = service.issue(changedUser);
      try (var executor = Executors.newFixedThreadPool(2)) {
        var first = executor.submit(() -> rotate(service, token));
        var second = executor.submit(() -> rotate(service, token));
        assertNotEquals(first.get(), second.get());
      }
    }
  }

  @Test
  void rejectsChangedAccountVersionWithoutChangingPassword() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var oldAccount = new User();
      oldAccount.setId(983413L);
      oldAccount.setPassword("same-hash");
      oldAccount.setAccountVersion(1L);
      var currentAccount = new User();
      currentAccount.setId(983413L);
      currentAccount.setPassword("same-hash");
      currentAccount.setAccountVersion(2L);
      var service = new RefreshSessionService(connection.template(), users);
      ReflectionTestUtils.setField(service, "expirationMillis", 120_000L);
      when(users.findById(983413L)).thenReturn(Optional.of(oldAccount));
      String token = service.issue(oldAccount);
      when(users.findById(983413L)).thenReturn(Optional.of(currentAccount));
      assertThrows(BadCredentialsException.class, () -> service.issue(oldAccount));
      assertThrows(BadCredentialsException.class, () -> service.rotateWithToken(token));
    }
  }

  @Test
  void rejectsMissingInactiveAndStaleUserSnapshotsWhenIssuing() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var service = new RefreshSessionService(connection.template(), users);
      var missing = user(983414L, "same-hash", 0L, true);
      when(users.findById(missing.getId())).thenReturn(Optional.empty());
      assertThrows(BadCredentialsException.class, () -> service.issue(missing));

      var inactive = user(983415L, "same-hash", 0L, false);
      when(users.findById(inactive.getId())).thenReturn(Optional.of(inactive));
      assertThrows(BadCredentialsException.class, () -> service.issue(inactive));

      var staleSnapshot = user(983416L, "old-hash", 1L, true);
      when(users.findById(staleSnapshot.getId()))
          .thenReturn(Optional.of(user(staleSnapshot.getId(), "new-hash", 1L, true)));
      assertThrows(BadCredentialsException.class, () -> service.issue(staleSnapshot));
    }
  }

  @Test
  void onlyOneActiveSessionCanBeIssuedUnlessTheExistingSessionIsReplaced() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var user = user(983417L, "same-hash", 1L, true);
      when(users.findById(user.getId())).thenReturn(Optional.of(user));
      var service = new RefreshSessionService(connection.template(), users);
      ReflectionTestUtils.setField(service, "expirationMillis", 120_000L);

      String first = service.issue(user);
      assertEquals("1", service.currentGeneration(user.getId()));
      assertThrows(ActiveSessionException.class, () -> service.issue(user));
      String replacement = service.issue(user, true);

      assertNotEquals(first, replacement);
      assertNotNull(service.currentGeneration(user.getId()));
      assertThrows(BadCredentialsException.class, () -> service.rotateWithToken(first));
    }
  }

  @Test
  void revokeAllInvalidatesTheActiveRefreshToken() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var user = user(983418L, "same-hash", 1L, true);
      when(users.findById(user.getId())).thenReturn(Optional.of(user));
      var service = new RefreshSessionService(connection.template(), users);
      ReflectionTestUtils.setField(service, "expirationMillis", 120_000L);
      String token = service.issue(user);

      service.revokeAllForUser(user.getId());

      assertThrows(BadCredentialsException.class, () -> service.rotateWithToken(token));
    }
  }

  private boolean rotate(RefreshSessionService service, String token) {
    try {
      service.rotateWithToken(token);
      return true;
    } catch (BadCredentialsException exception) {
      return false;
    }
  }

  @Test
  void logoutAndNewLoginInvalidateThePreviousSessionGeneration() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var user = user(983419L, "same-hash", 1L, true);
      when(users.findById(user.getId())).thenReturn(Optional.of(user));
      var service = new RefreshSessionService(connection.template(), users);
      ReflectionTestUtils.setField(service, "expirationMillis", 120_000L);
      String previousToken = service.issue(user);
      String previousGeneration = service.currentGeneration(user.getId());

      service.revoke(previousToken);
      assertThrows(
          AuthStoreUnavailableException.class, () -> service.currentGeneration(user.getId()));
      service.issue(user);

      assertNotEquals(previousGeneration, service.currentGeneration(user.getId()));
    }
  }

  @Test
  void stepUpProofIsInvalidAfterLogoutAndANewLogin() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var users = mock(UserRepository.class);
      var user = user(983420L, "same-hash", 1L, true);
      when(users.findById(user.getId())).thenReturn(Optional.of(user));
      var sessions = new RefreshSessionService(connection.template(), users);
      ReflectionTestUtils.setField(sessions, "expirationMillis", 120_000L);
      var jwt = new JwtService("ZmFrZS10ZXN0LXNlY3JldC1sb25nLWVub3VnaC1mb3ItaHMyNTYtMzI=", 60_000L);
      String refresh = sessions.issue(user);
      String proof = jwt.generateStepUpProof(user, sessions.currentGeneration(user.getId()));
      assertTrue(jwt.isStepUpProofValid(proof, user, sessions.currentGeneration(user.getId())));

      sessions.revoke(refresh);
      sessions.issue(user);

      assertFalse(jwt.isStepUpProofValid(proof, user, sessions.currentGeneration(user.getId())));
    }
  }

  @Test
  void refusesToReturnAGenerationWhenNoActiveSessionExists() {
    String url = System.getenv().getOrDefault("SPRING_DATA_REDIS_URL", "redis://localhost:6379");
    try (var connection = new DedicatedRedis(url, Duration.ofSeconds(2))) {
      clearRefreshState(connection);
      var service = new RefreshSessionService(connection.template(), mock(UserRepository.class));

      assertThrows(AuthStoreUnavailableException.class, () -> service.currentGeneration(983414L));
    }
  }

  private void clearRefreshState(DedicatedRedis connection) {
    var keys = connection.template().keys("nss:auth:refresh:*");
    if (keys != null && !keys.isEmpty()) connection.template().delete(keys);
  }

  private User user(Long id, String password, Long accountVersion, boolean active) {
    var user = new User();
    user.setId(id);
    user.setPassword(password);
    user.setAccountVersion(accountVersion);
    user.setAtivo(active);
    return user;
  }
}
