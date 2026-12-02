package com.example.nss.user.security;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.shared.security.filter.JwtAuthenticationFilter;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {
  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void rejectsStepUpProofUsedAsBearerAccessToken() throws Exception {
    User user = user();
    JwtService jwt =
        new JwtService("ZmFrZS10ZXN0LXNlY3JldC1sb25nLWVub3VnaC1mb3ItaHMyNTYtMzI=", 60_000);
    assertAnonymousToken(jwt, user, jwt.generateStepUpProof(user, "generation-1"));
  }

  @Test
  void rejectsAccessTokenWithoutSessionGeneration() throws Exception {
    User user = user();
    JwtService jwt =
        new JwtService("ZmFrZS10ZXN0LXNlY3JldC1sb25nLWVub3VnaC1mb3ItaHMyNTYtMzI=", 60_000);
    assertAnonymousToken(jwt, user, unboundAccessToken(user));
  }

  private void assertAnonymousToken(JwtService jwt, User user, String token) throws Exception {
    CustomUserDetailsService users = mock(CustomUserDetailsService.class);
    when(users.loadById(user.getId())).thenReturn(new VersionedUserDetails(user, List.of("USER")));
    ObjectProvider<StringRedisTemplate> redis = mock(ObjectProvider.class);
    when(redis.getIfAvailable()).thenReturn(null);
    var filter = new JwtAuthenticationFilter(jwt, users, redis);
    var request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer " + token);
    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    assertNull(SecurityContextHolder.getContext().getAuthentication());
  }

  private String unboundAccessToken(User user) {
    var key =
        Keys.hmacShaKeyFor(
            Decoders.BASE64.decode("ZmFrZS10ZXN0LXNlY3JldC1sb25nLWVub3VnaC1mb3ItaHMyNTYtMzI="));
    Date now = new Date();
    return Jwts.builder()
        .subject(String.valueOf(user.getId()))
        .claim("tokenType", "access")
        .claim("accountRevision", VersionedUserDetails.revision(user))
        .claim("accountVersion", VersionedUserDetails.accountVersion(user))
        .issuedAt(now)
        .expiration(new Date(now.getTime() + 60_000L))
        .signWith(key)
        .compact();
  }

  private User user() {
    User user = new User();
    user.setId(42L);
    user.setEmail("jwt@nss.test");
    user.setPassword("encoded");
    user.setAtivo(true);
    user.setAccountType(AccountType.USER);
    user.setAccountVersion(0L);
    user.setAuthorizationVersion(0L);
    return user;
  }

  @Test
  void treatsRedisFailureDuringSessionCheckAsAnonymous() throws Exception {
    User user = new User();
    user.setId(42L);
    user.setEmail("jwt@nss.test");
    user.setPassword("encoded");
    user.setAtivo(true);
    user.setAccountType(AccountType.USER);
    user.setAccountVersion(0L);
    user.setAuthorizationVersion(0L);
    VersionedUserDetails details = new VersionedUserDetails(user);

    JwtService jwt = mock(JwtService.class);
    CustomUserDetailsService users = mock(CustomUserDetailsService.class);
    ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    ValueOperations<String, String> values = mock(ValueOperations.class);
    when(jwt.extractUserId("token")).thenReturn(42L);
    when(jwt.extractSessionGeneration("token")).thenReturn("generation");
    when(jwt.isAccessTokenValid("token", details)).thenReturn(true);
    when(users.loadById(42L)).thenReturn(details);
    when(provider.getIfAvailable()).thenReturn(redis);
    when(redis.opsForValue()).thenReturn(values);
    when(values.get(anyString())).thenThrow(new IllegalStateException("redis indisponível"));

    var filter = new JwtAuthenticationFilter(jwt, users, provider);
    var request = new MockHttpServletRequest();
    request.addHeader("Authorization", "Bearer token");
    var response = new MockHttpServletResponse();
    filter.doFilter(request, response, new MockFilterChain());

    assertNull(SecurityContextHolder.getContext().getAuthentication());

    SecurityContextHolder.clearContext();
    when(provider.getIfAvailable()).thenThrow(new IllegalStateException("provider indisponível"));
    var providerFailureRequest = new MockHttpServletRequest();
    providerFailureRequest.addHeader("Authorization", "Bearer token");
    filter.doFilter(providerFailureRequest, new MockHttpServletResponse(), new MockFilterChain());
    assertNull(SecurityContextHolder.getContext().getAuthentication());
  }
}
