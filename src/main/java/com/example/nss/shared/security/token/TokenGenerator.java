package com.example.nss.shared.security.token;

@FunctionalInterface
public interface TokenGenerator {
  void nextBytes(byte[] bytes);
}
