package com.example.nss.user.security;

import com.example.nss.shared.security.authentication.AccessTokenVerifier;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import com.example.nss.user.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import java.util.function.Function;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService implements AccessTokenVerifier {

  private final SecretKey signingKey;
  private final long expiration;

  public JwtService(
      @Value("${jwt.secret}") String secret, @Value("${jwt.expiration}") long expiration) {
    try {
      this.signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
    } catch (DecodingException exception) {
      throw new IllegalStateException(
          "JWT_SECRET deve ser uma chave Base64 válida; gere-a com `openssl rand -base64 64`",
          exception);
    }
    this.expiration = expiration;
  }

  public String generateToken(User user, String sessionGeneration) {
    requireGeneration(sessionGeneration);
    Date issuedAt = new Date();
    Date expirationDate = new Date(issuedAt.getTime() + expiration);

    var builder =
        Jwts.builder()
            .subject(String.valueOf(user.getId()))
            .claim("accountRevision", VersionedUserDetails.revision(user))
            .claim("accountVersion", VersionedUserDetails.accountVersion(user))
            .issuedAt(issuedAt)
            .expiration(expirationDate)
            .claim("tokenType", "access")
            .claim("sessionGeneration", sessionGeneration);
    return builder.signWith(signingKey).compact();
  }

  public String generateStepUpProof(User user, String sessionGeneration) {
    requireGeneration(sessionGeneration);
    Date issuedAt = new Date();
    Date expirationDate = new Date(issuedAt.getTime() + 300_000L);
    return Jwts.builder()
        .subject(String.valueOf(user.getId()))
        .claim("tokenType", "step-up")
        .claim("stepUp", true)
        .claim("sessionGeneration", sessionGeneration)
        .claim("accountRevision", VersionedUserDetails.revision(user))
        .claim("accountVersion", VersionedUserDetails.accountVersion(user))
        .issuedAt(issuedAt)
        .expiration(expirationDate)
        .signWith(signingKey)
        .compact();
  }

  @Override
  public long extractUserId(String token) {
    return Long.parseLong(extractClaim(token, Claims::getSubject));
  }

  public boolean isTokenValid(String token, long userId, boolean enabled) {
    long tokenUserId = extractUserId(token);
    String tokenType = extractClaim(token, claims -> claims.get("tokenType", String.class));
    String sessionGeneration = extractSessionGeneration(token);

    return "access".equals(tokenType)
        && sessionGeneration != null
        && !sessionGeneration.isBlank()
        && tokenUserId == userId
        && enabled
        && !isTokenExpired(token);
  }

  @Override
  public boolean isAccessTokenValid(String token, AuthenticatedPrincipal account) {
    return isTokenValid(token, account.accountId(), account.isEnabled())
        && hasAccountRevision(token, account.accountRevision())
        && hasAccountVersion(token, account.accountVersion());
  }

  public boolean hasAccountRevision(String token, long revision) {
    Long tokenRevision = extractClaim(token, claims -> claims.get("accountRevision", Long.class));
    return tokenRevision != null && tokenRevision == revision;
  }

  public boolean hasAccountVersion(String token, long accountVersion) {
    Long tokenVersion = extractClaim(token, claims -> claims.get("accountVersion", Long.class));
    return tokenVersion != null && tokenVersion == accountVersion;
  }

  @Override
  public String extractSessionGeneration(String token) {
    return extractClaim(token, claims -> claims.get("sessionGeneration", String.class));
  }

  public boolean isStepUpProofValid(String token, User user, String activeSessionGeneration) {
    try {
      requireGeneration(activeSessionGeneration);
      Claims claims =
          Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
      return "step-up".equals(claims.get("tokenType", String.class))
          && Boolean.TRUE.equals(claims.get("stepUp", Boolean.class))
          && activeSessionGeneration.equals(claims.get("sessionGeneration", String.class))
          && String.valueOf(user.getId()).equals(claims.getSubject())
          && claims.getExpiration().after(new Date())
          && Long.valueOf(VersionedUserDetails.revision(user))
              .equals(claims.get("accountRevision", Long.class))
          && Long.valueOf(VersionedUserDetails.accountVersion(user))
              .equals(claims.get("accountVersion", Long.class));
    } catch (RuntimeException exception) {
      return false;
    }
  }

  private void requireGeneration(String generation) {
    if (generation == null || generation.isBlank())
      throw new IllegalArgumentException("Geração de sessão ativa obrigatória");
  }

  private boolean isTokenExpired(String token) {
    return extractExpiration(token).before(new Date());
  }

  private Date extractExpiration(String token) {
    return extractClaim(token, Claims::getExpiration);
  }

  private <T> T extractClaim(String token, Function<Claims, T> resolver) {
    Claims claims =
        Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();

    return resolver.apply(claims);
  }
}
