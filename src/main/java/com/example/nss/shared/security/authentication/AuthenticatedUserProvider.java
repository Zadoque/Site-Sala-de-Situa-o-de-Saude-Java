package com.example.nss.shared.security.authentication;

@FunctionalInterface
public interface AuthenticatedUserProvider {
  AuthenticatedPrincipal loadById(long accountId);
}
