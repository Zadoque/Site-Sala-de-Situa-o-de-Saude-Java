package com.example.nss.shared.security;

public interface AuthorizationDeniedRecorder {
  void recordAuthorizationDenied(Long actorId, String reason);
}
