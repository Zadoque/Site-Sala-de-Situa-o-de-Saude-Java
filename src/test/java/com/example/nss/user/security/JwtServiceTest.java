package com.example.nss.user.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.user.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;

class JwtServiceTest {
  private final JwtService jwt =
      new JwtService("ZmFrZS10ZXN0LXNlY3JldC1sb25nLWVub3VnaC1mb3ItaHMyNTYtMzI=", 60_000);

  @Test
  void acceptsAnEnabledUserBoundToTheToken() {
    User entity = entity(42L);
    UserDetails details = details("user@nss.test", false);
    String token = jwt.generateToken(entity);

    assertEquals(42L, jwt.extractUserId(token));
    assertTrue(jwt.isTokenValid(token, entity.getId(), details.isEnabled()));
  }

  @Test
  void rejectsAPreviouslyIssuedTokenWhenTheUserIsDisabled() {
    User entity = entity(42L);
    UserDetails disabled = details("user@nss.test", true);

    assertFalse(jwt.isTokenValid(jwt.generateToken(entity), entity.getId(), disabled.isEnabled()));
  }

  @Test
  void doesNotUseTheEmailAsTheJwtIdentity() {
    String token = jwt.generateToken(entity(42L));

    assertEquals(42L, jwt.extractUserId(token));
  }

  @Test
  void rejectsASecretThatIsNotBase64() {
    assertThrows(IllegalStateException.class, () -> new JwtService("not-a-base64-secret", 60_000));
  }

  @Test
  void validatesStepUpProofOnlyForItsUser() {
    User user = entity(42L);
    String proof = jwt.generateStepUpProof(user);

    assertTrue(jwt.isStepUpProofValid(proof, user));
    User other = entity(43L);
    assertFalse(jwt.isStepUpProofValid(proof, other));
  }

  @Test
  void rejectsStepUpProofAfterEitherAccountOrAuthorizationVersionChanges() {
    User user = entity(42L);
    user.setAuthorizationVersion(4L);
    String proof = jwt.generateStepUpProof(user);

    User accountChanged = entity(42L);
    accountChanged.setAuthorizationVersion(4L);
    accountChanged.setAccountVersion(1L);
    assertFalse(jwt.isStepUpProofValid(proof, accountChanged));

    User authorizationChanged = entity(42L);
    authorizationChanged.setAuthorizationVersion(5L);
    assertFalse(jwt.isStepUpProofValid(proof, authorizationChanged));
  }

  @Test
  void jwtRevisionUsesAuthorizationVersionWhenPresent() {
    User entity = entity(42L);
    entity.setAccountVersion(3L);
    entity.setAuthorizationVersion(9L);

    String token = jwt.generateToken(entity);
    assertEquals(9L, VersionedUserDetails.revision(entity));
    assertTrue(jwt.hasAccountRevision(token, 9L));
    assertFalse(jwt.hasAccountRevision(token, 3L));
    assertTrue(jwt.hasAccountVersion(token, 3L));
    assertFalse(jwt.hasAccountVersion(token, 9L));
  }

  @Test
  void carriesSessionGenerationOnlyWhenRefreshSessionProvidesIt() {
    User entity = entity(42L);

    assertEquals(
        "generation-1", jwt.extractSessionGeneration(jwt.generateToken(entity, "generation-1")));
    assertNull(jwt.extractSessionGeneration(jwt.generateToken(entity)));
  }

  @Test
  void rejectsLegacyAccessTokensWithoutAnAccountVersionClaim() {
    var key =
        Keys.hmacShaKeyFor(
            Decoders.BASE64.decode("ZmFrZS10ZXN0LXNlY3JldC1sb25nLWVub3VnaC1mb3ItaHMyNTYtMzI="));
    String legacyToken =
        Jwts.builder()
            .subject("42")
            .claim("accountRevision", 0L)
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + 60_000))
            .signWith(key)
            .compact();

    assertFalse(jwt.hasAccountVersion(legacyToken, 0L));
  }

  private User entity(long id) {
    User user = new User();
    user.setAccountVersion(0L);
    user.setId(id);
    user.setEmail("user@nss.test");
    user.setAtivo(true);
    return user;
  }

  private UserDetails details(String email, boolean disabled) {
    return org.springframework.security.core.userdetails.User.withUsername(email)
        .password("ignored")
        .roles("USER")
        .disabled(disabled)
        .build();
  }
}
