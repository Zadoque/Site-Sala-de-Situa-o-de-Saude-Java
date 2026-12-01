package com.example.nss.shared.security.authentication;

public interface AuthenticatedUserProvider {
  AuthenticatedPrincipal loadById(long accountId);
}
