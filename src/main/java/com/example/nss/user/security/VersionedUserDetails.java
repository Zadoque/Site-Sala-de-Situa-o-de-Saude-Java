package com.example.nss.user.security;

import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import com.example.nss.user.entity.User;
import java.util.LinkedHashSet;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Includes the account revision already loaded with the user's authorities. */
public final class VersionedUserDetails extends org.springframework.security.core.userdetails.User
    implements AuthenticatedPrincipal {
  private static final long serialVersionUID = 1L;
  private final long revisionValue;
  private final long accountVersionValue;
  private final long userId;

  public VersionedUserDetails(User user) {
    this(user, List.of());
  }

  public VersionedUserDetails(User user, List<String> roleCodes) {
    this(user, roleCodes, List.of());
  }

  public VersionedUserDetails(User user, List<String> roleCodes, List<String> grantCodes) {
    super(
        user.getEmail(),
        user.getPassword(),
        user.isAtivo(),
        true,
        true,
        true,
        authorities(user, roleCodes, grantCodes));
    revisionValue = revision(user);
    accountVersionValue = accountVersion(user);
    userId = user.getId();
  }

  private static List<SimpleGrantedAuthority> authorities(
      User user, List<String> roleCodes, List<String> grantCodes) {
    var codes = new LinkedHashSet<String>();
    codes.add(user.getAccountType().name());
    if (roleCodes != null) codes.addAll(roleCodes);
    var authorities =
        codes.stream()
            .map(code -> new SimpleGrantedAuthority("ROLE_" + code))
            .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    if (grantCodes != null) {
      grantCodes.stream()
          .distinct()
          .map(code -> new SimpleGrantedAuthority("PERM_" + code))
          .forEach(authorities::add);
    }
    return authorities;
  }

  public static long revision(User user) {
    if (user.getAuthorizationVersion() != null) {
      return user.getAuthorizationVersion();
    }
    if (user.getAccountVersion() == null) {
      throw new IllegalStateException("Conta ainda não foi persistida");
    }
    return user.getAccountVersion();
  }

  public static long accountVersion(User user) {
    if (user.getAccountVersion() == null) {
      throw new IllegalStateException("Conta ainda não foi persistida");
    }
    return user.getAccountVersion();
  }

  @Override
  public long accountId() {
    return userId;
  }

  @Override
  public long accountRevision() {
    return revisionValue;
  }

  @Override
  public long accountVersion() {
    return accountVersionValue;
  }
}
