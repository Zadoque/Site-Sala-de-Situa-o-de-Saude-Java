package com.example.nss.analytics.security;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.exception.InvalidFilterException;
import com.example.nss.shared.repository.GrantScopeRepository;
import com.example.nss.shared.security.authentication.AuthenticatedPrincipal;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** Applies human analytics RBAC and the active grant's territorial scope. */
@Service
@RequiredArgsConstructor
public class HumanAnalyticsAuthorization {
  private static final List<String> BROAD_ROLES =
      List.of(
          "ROLE_ADMINISTRADOR",
          "ROLE_CHEFE_GERAL",
          "ROLE_ANALISTA_DADOS",
          "ROLE_AGENTE_EPIDEMIOLOGICO",
          "ROLE_ESCRITOR_CHEFE");
  private static final List<String> FILTER_FIELD_ORDER =
      List.of(
          "year",
          "month",
          "sex",
          "ageBand",
          "disease",
          "municipalityCode",
          "districtCode",
          "ufCode",
          "regionCode");

  private final GrantScopeRepository repository;
  private final Validator validator;

  @Value("${nss.public.human-analytics-enabled:false}")
  private boolean publicEnabled;

  public boolean publicEnabled() {
    return publicEnabled;
  }

  public boolean isPublicOrAllowed(Authentication authentication) {
    return publicEnabled && authentication instanceof AnonymousAuthenticationToken;
  }

  public boolean isQueryAllowed(
      Authentication authentication, Geography geography, EpidemiologyFilterRequest filter) {
    if (isPublicOrAllowed(authentication)) {
      validate(filter);
      return true;
    }
    return isAllowed(authentication, geography, filter);
  }

  public boolean canReadPublicMetadata(Authentication authentication) {
    return isPublicOrAllowed(authentication) || canRead(authentication);
  }

  public void requireHuman(
      Authentication authentication, Geography geography, EpidemiologyFilterRequest filter) {
    validate(filter);
    if (hasBroadRole(authentication)) return;
    long userId = accountId(authentication);
    List<String> scopes = repository.activeScopes(userId, "map.human.view");
    if (scopes.stream().noneMatch(scope -> matches(scope, geography, filter))) {
      throw new AccessDeniedException("O grant não cobre o território solicitado");
    }
  }

  public boolean isAllowed(
      Authentication authentication, Geography geography, EpidemiologyFilterRequest filter) {
    requireHuman(authentication, geography, filter);
    return true;
  }

  public boolean canRead(Authentication authentication) {
    if (hasBroadRole(authentication)) return true;
    long userId = accountId(authentication);
    if (repository.activeScopes(userId, "map.human.view").isEmpty()) {
      throw new AccessDeniedException("Sem grant para analytics humano");
    }
    return true;
  }

  private boolean matches(String encoded, Geography geography, EpidemiologyFilterRequest filter) {
    String[] parts = encoded.split(":", 2);
    String type = parts[0].toUpperCase(Locale.ROOT);
    String id = parts.length == 2 ? parts[1] : "";
    if (type.isBlank()) return ":".equals(encoded);
    if ("MUNICIPALITY".equals(type))
      return (geography == Geography.MUNICIPALITY
              || geography == Geography.DISTRICT
              || geography == Geography.NEIGHBORHOOD)
          && Objects.equals(id, filter.municipalityCode());
    if ("DISTRICT".equals(type))
      return (geography == Geography.DISTRICT || geography == Geography.NEIGHBORHOOD)
          && Objects.equals(id, filter.districtCode());
    if ("UF".equals(type)) {
      String requestedUf = requestedUf(filter);
      return requestedUf != null && Objects.equals(id, requestedUf);
    }
    if ("REGION".equals(type)) {
      String requestedRegion =
          filter.regionCode() != null
              ? filter.regionCode()
              : regionFor(filter.ufCode(), filter.municipalityCode());
      return requestedRegion != null && Objects.equals(id, requestedRegion);
    }
    return false;
  }

  private String requestedUf(EpidemiologyFilterRequest filter) {
    if (filter.ufCode() != null) return filter.ufCode();
    return filter.municipalityCode() == null ? null : filter.municipalityCode().substring(0, 2);
  }

  private void validate(EpidemiologyFilterRequest filter) {
    if (filter == null) throw new InvalidFilterException("Parâmetro epidemiológico inválido");
    validator.validate(filter).stream()
        .min(
            java.util.Comparator.comparingInt(
                violation -> FILTER_FIELD_ORDER.indexOf(violation.getPropertyPath().toString())))
        .map(ConstraintViolation::getMessage)
        .ifPresent(
            message -> {
              throw new InvalidFilterException(message);
            });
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
    return authentication.getAuthorities().stream()
        .map(authority -> authority.getAuthority())
        .anyMatch(BROAD_ROLES::contains);
  }

  private long accountId(Authentication authentication) {
    if (authentication.getPrincipal() instanceof AuthenticatedPrincipal principal)
      return principal.accountId();
    throw new AccessDeniedException("Sessão sem identidade verificável");
  }
}
