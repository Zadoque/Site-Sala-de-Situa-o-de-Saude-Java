package com.example.nss.shared.service;

import com.example.nss.analytics.entity.EpidemiologyFilter;
import com.example.nss.user.security.VersionedUserDetails;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** Applies the active grant's territorial scope after the HTTP permission check. */
@Service
@RequiredArgsConstructor
public class GrantScopeAuthorization {
  private final JdbcTemplate jdbc;

  public void requireHuman(Authentication authentication, EpidemiologyFilter filter) {
    if (hasBroadRole(authentication)) return;
    long userId = accountId(authentication);
    if (!hasScope(userId, "map.human.view", filter)) {
      throw new AccessDeniedException("O grant não cobre o território solicitado");
    }
  }

  public void requireAnimal(Authentication authentication) {
    if (hasBroadRole(authentication)) return;
    long userId = accountId(authentication);
    List<String> scopes = jdbc.queryForList(
        "SELECT COALESCE(scope_type, '') || ':' || COALESCE(scope_id, '') "
            + "FROM identity.user_grants WHERE user_id = ? AND permission_code = 'map.animal.view' AND status = 'ACTIVE'",
        String.class, userId);
    // The V1 animal endpoints have no clinic filter; scoped grants cannot safely be widened.
    if (scopes.stream().anyMatch(scope -> scope.equals(":"))) return;
    throw new AccessDeniedException("O grant animal possui escopo incompatível com esta consulta");
  }

  private boolean hasScope(long userId, String permission, EpidemiologyFilter filter) {
    List<String> scopes = jdbc.queryForList(
        "SELECT COALESCE(scope_type, '') || ':' || COALESCE(scope_id, '') "
            + "FROM identity.user_grants WHERE user_id = ? AND permission_code = ? AND status = 'ACTIVE'",
        String.class, userId, permission);
    return scopes.stream().anyMatch(scope -> matches(scope, filter));
  }

  private boolean matches(String encoded, EpidemiologyFilter filter) {
    String[] parts = encoded.split(":", 2);
    String type = parts[0].toUpperCase(Locale.ROOT);
    String id = parts.length == 2 ? parts[1] : "";
    if (type.isBlank()) return true;
    if ("MUNICIPALITY".equals(type)) return id.equals(filter.municipalityCode());
    if ("DISTRICT".equals(type)) return id.equals(filter.districtCode());
    if ("UF".equals(type)) {
      return id.equals(filter.ufCode())
          || (filter.municipalityCode() != null && id.equals(filter.municipalityCode().substring(0, 2)));
    }
    if ("REGION".equals(type)) {
      return id.equals(filter.regionCode()) || id.equals(regionFor(filter.ufCode(), filter.municipalityCode()));
    }
    return false;
  }

  private String regionFor(String uf, String municipality) {
    String code = uf != null ? uf : municipality == null ? null : municipality.substring(0, 2);
    if (code == null) return null;
    return switch (code) {
      case "11", "12", "13", "14", "15", "16", "17" -> "N";
      case "21", "22", "23", "24", "25", "26", "27", "28", "29" -> "NE";
      case "31", "32", "33", "35" -> "SE";
      case "41", "42", "43" -> "S";
      case "50", "51", "52", "53" -> "CO";
      default -> null;
    };
  }

  private boolean hasBroadRole(Authentication authentication) {
    return authentication.getAuthorities().stream().map(a -> a.getAuthority())
        .anyMatch(a -> List.of("ROLE_ADMIN", "ROLE_ADMINISTRADOR", "ROLE_CHEFE_GERAL", "ROLE_ANALISTA_DADOS").contains(a));
  }

  private long accountId(Authentication authentication) {
    if (authentication.getPrincipal() instanceof VersionedUserDetails details) return details.accountId();
    throw new AccessDeniedException("Sessão sem identidade verificável");
  }
}
