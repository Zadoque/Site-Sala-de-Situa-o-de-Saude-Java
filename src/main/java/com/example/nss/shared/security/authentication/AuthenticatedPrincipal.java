package com.example.nss.shared.security.authentication;

import org.springframework.security.core.userdetails.UserDetails;

public interface AuthenticatedPrincipal extends UserDetails {
  long accountId();

  long accountRevision();

  long accountVersion();
}
