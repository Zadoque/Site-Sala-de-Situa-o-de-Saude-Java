package com.example.nss.shared.security.authentication;

public interface AccessTokenVerifier {
  long extractUserId(String token);

  String extractSessionGeneration(String token);

  boolean isAccessTokenValid(String token, AuthenticatedPrincipal account);
}
