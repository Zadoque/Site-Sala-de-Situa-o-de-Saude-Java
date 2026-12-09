package com.example.nss.analytics.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.exception.InvalidFilterException;
import com.example.nss.shared.repository.GrantScopeRepository;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.VersionedUserDetails;
import com.example.nss.veterinary.security.AnimalAnalyticsAuthorization;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

class HumanAnalyticsAuthorizationTest {
  private final GrantScopeRepository repository =
      org.mockito.Mockito.mock(GrantScopeRepository.class);
  private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
  private final HumanAnalyticsAuthorization authorization =
      new HumanAnalyticsAuthorization(repository, validator);
  private final AnimalAnalyticsAuthorization animalAuthorization =
      new AnimalAnalyticsAuthorization(repository);

  @Test
  void publicAnalyticsFlagsAreIndependentAndOffByDefault() {
    var anonymous =
        new AnonymousAuthenticationToken(
            "test", "visitor", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
    assertTrue(!authorization.isPublicOrAllowed(anonymous));
    assertTrue(!animalAuthorization.isPublicOrAllowed(anonymous));
    ReflectionTestUtils.setField(authorization, "publicEnabled", true);
    assertTrue(authorization.isPublicOrAllowed(anonymous));
    assertTrue(!animalAuthorization.isPublicOrAllowed(anonymous));
    ReflectionTestUtils.setField(animalAuthorization, "publicEnabled", true);
    assertTrue(animalAuthorization.isPublicOrAllowed(anonymous));
    assertTrue(!authorization.isPublicOrAllowed(null));
    assertTrue(!animalAuthorization.isPublicOrAllowed(null));
    assertTrue(!authorization.isPublicOrAllowed(authentication()));
  }

  @Test
  void publicHumanQueriesKeepFilterValidationAndMetadataPolicy() {
    var anonymous =
        new AnonymousAuthenticationToken(
            "test", "visitor", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
    var valid = filter(null, null, null, null);
    ReflectionTestUtils.setField(authorization, "publicEnabled", true);

    assertTrue(authorization.isQueryAllowed(anonymous, Geography.REGION, valid));
    assertTrue(authorization.canReadPublicMetadata(anonymous));
    assertThrows(
        InvalidFilterException.class,
        () ->
            authorization.isQueryAllowed(
                anonymous,
                Geography.REGION,
                new EpidemiologyFilterRequest(
                    "DENG", 2026, 13, null, null, null, null, null, null)));
    verifyNoInteractions(repository);
  }

  @Test
  void acceptsMunicipalityGrantAndRejectsAnotherMunicipality() {
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("MUNICIPALITY:3301009"));
    var auth = new UsernamePasswordAuthenticationToken(details(), null, details().getAuthorities());
    var filter =
        new EpidemiologyFilterRequest("DENG", 2026, null, null, null, "3301009", null, null, null);
    assertDoesNotThrow(() -> authorization.requireHuman(auth, Geography.MUNICIPALITY, filter));
    var other =
        new EpidemiologyFilterRequest("DENG", 2026, null, null, null, "3302403", null, null, null);
    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.MUNICIPALITY, other));
  }

  @Test
  void invalidFiltersFailBeforeAnyAuthorizationLookup() {
    var auth = authentication();
    var invalid =
        new EpidemiologyFilterRequest("DENG", 2026, 13, null, null, null, null, null, null);

    var exception =
        assertThrows(
            InvalidFilterException.class,
            () -> authorization.requireHuman(auth, Geography.MUNICIPALITY, invalid));

    org.junit.jupiter.api.Assertions.assertEquals(
        "Parâmetro month deve estar entre 1 e 12", exception.getMessage());
    verifyNoInteractions(repository);
  }

  @Test
  void matchesDistrictAndMunicipalityDerivedUfScopes() {
    var auth = authentication();
    when(repository.activeScopes(7L, "map.human.view"))
        .thenReturn(List.of("DISTRICT:CG_DIST_SEDE"));
    assertDoesNotThrow(
        () ->
            authorization.requireHuman(
                auth, Geography.DISTRICT, filter(null, "CG_DIST_SEDE", null, null)));

    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("UF:33"));
    assertDoesNotThrow(
        () ->
            authorization.requireHuman(
                auth, Geography.MUNICIPALITY, filter("3301009", null, null, null)));
    assertThrows(
        AccessDeniedException.class,
        () ->
            authorization.requireHuman(
                auth, Geography.MUNICIPALITY, filter("4106902", null, null, null)));
  }

  @Test
  void matchesRegionExplicitlyAndFromMunicipalityOrUf() {
    var auth = authentication();
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("REGION:SE"));
    assertDoesNotThrow(
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, null, "SE")));
    assertDoesNotThrow(
        () ->
            authorization.requireHuman(
                auth, Geography.MUNICIPALITY, filter("3301009", null, null, null)));
    assertDoesNotThrow(
        () -> authorization.requireHuman(auth, Geography.STATE, filter(null, null, "35", null)));
    assertThrows(
        AccessDeniedException.class,
        () ->
            authorization.requireHuman(
                auth, Geography.MUNICIPALITY, filter("4106902", null, null, null)));
  }

  @Test
  void derivesEveryBrazilianRegionFromUfAndDeniesUnknownUf() {
    var auth = authentication();
    var regionCodes =
        java.util.Map.of(
            "N", List.of("11", "12", "13", "14", "15", "16", "17"),
            "NE", List.of("21", "22", "23", "24", "25", "26", "27", "28", "29"),
            "SE", List.of("31", "32", "33", "35"),
            "S", List.of("41", "42", "43"),
            "CO", List.of("50", "51", "52", "53"));
    for (var region : regionCodes.entrySet()) {
      when(repository.activeScopes(7L, "map.human.view"))
          .thenReturn(List.of("REGION:" + region.getKey()));
      for (String uf : region.getValue()) {
        assertDoesNotThrow(
            () -> authorization.requireHuman(auth, Geography.STATE, filter(null, null, uf, null)));
      }
    }
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("REGION:SE"));
    for (String uf : List.of("00", "54", "99")) {
      assertThrows(
          AccessDeniedException.class,
          () -> authorization.requireHuman(auth, Geography.STATE, filter(null, null, uf, null)));
    }
  }

  @Test
  void canReadRequiresAnActiveGrantUnlessTheUserHasABroadRole() {
    var auth = authentication();
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of());
    assertThrows(AccessDeniedException.class, () -> authorization.canRead(auth));

    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("REGION:SE"));
    assertDoesNotThrow(() -> authorization.canRead(auth));
    assertDoesNotThrow(() -> authorization.canRead(authenticationWithRole("ROLE_ANALISTA_DADOS")));
  }

  @Test
  void appliesMunicipalityDistrictAndUfScopesAtTheirAuthorizedGeographies() {
    var auth = authentication();
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("MUNICIPALITY:3301009"));
    for (Geography geography :
        List.of(Geography.MUNICIPALITY, Geography.DISTRICT, Geography.NEIGHBORHOOD)) {
      assertDoesNotThrow(
          () -> authorization.requireHuman(auth, geography, filter("3301009", null, null, null)));
    }

    when(repository.activeScopes(7L, "map.human.view"))
        .thenReturn(List.of("DISTRICT:CG_DIST_SEDE"));
    assertDoesNotThrow(
        () ->
            authorization.requireHuman(
                auth, Geography.NEIGHBORHOOD, filter(null, "CG_DIST_SEDE", null, null)));
    assertThrows(
        AccessDeniedException.class,
        () ->
            authorization.requireHuman(
                auth, Geography.MUNICIPALITY, filter("3301009", null, null, null)));

    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("uf:33"));
    assertDoesNotThrow(
        () -> authorization.requireHuman(auth, Geography.STATE, filter(null, null, "33", null)));
    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.STATE, filter(null, null, null, null)));
  }

  @Test
  void rejectsMissingFiltersAndUnknownDerivedRegionsBeforeReturningAllowed() {
    var auth = authentication();
    assertThrows(
        InvalidFilterException.class,
        () -> authorization.requireHuman(auth, Geography.REGION, null));
    verifyNoInteractions(repository);

    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("REGION:SE"));
    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, null, null)));
    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, "99", null)));
    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, null, "NE")));
  }

  @Test
  void isAllowedReturnsTrueForBroadAndMatchingGrantAccess() {
    assertTrue(
        authorization.isAllowed(
            authenticationWithRole("ROLE_ADMINISTRADOR"),
            Geography.REGION,
            filter(null, null, null, null)));

    var auth = authentication();
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("REGION:SE"));
    assertTrue(authorization.isAllowed(auth, Geography.REGION, filter(null, null, "33", null)));
  }

  @Test
  void legacyAdminAuthorityDoesNotBypassExplicitGrantChecks() {
    var authentication = authenticationWithRole("ROLE_ADMIN");
    assertThrows(
        AccessDeniedException.class,
        () ->
            authorization.requireHuman(
                authentication, Geography.REGION, filter(null, null, null, null)));
    assertThrows(
        AccessDeniedException.class, () -> animalAuthorization.requireAnimal(authentication));
  }

  @Test
  void emptyScopeTypeIsGlobalAndUnknownScopeIsDenied() {
    var auth = authentication();
    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of(":"));
    assertDoesNotThrow(
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, null, null)));

    when(repository.activeScopes(7L, "map.human.view")).thenReturn(List.of("WARD:12"));
    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, null, null)));
  }

  @Test
  void everyRfcMapRoleBypassesGrantAndAnimalScopeChecks() {
    for (String role :
        List.of(
            "ROLE_ADMINISTRADOR",
            "ROLE_CHEFE_GERAL",
            "ROLE_AGENTE_EPIDEMIOLOGICO",
            "ROLE_ANALISTA_DADOS",
            "ROLE_ESCRITOR_CHEFE")) {
      var authentication = authenticationWithRole(role);
      assertDoesNotThrow(
          () ->
              authorization.requireHuman(
                  authentication, Geography.REGION, filter(null, null, null, null)));
      assertDoesNotThrow(() -> animalAuthorization.requireAnimal(authentication));
    }
    verifyNoInteractions(repository);
  }

  @Test
  void administratorRetainsMapAuthorityWhenCombinedWithAnotherRole() {
    var authentication = authenticationWithRoles("ROLE_ADMINISTRADOR", "ROLE_ESCRITOR");

    assertDoesNotThrow(
        () ->
            authorization.requireHuman(
                authentication, Geography.REGION, filter(null, null, null, null)));
    assertDoesNotThrow(() -> animalAuthorization.requireAnimal(authentication));
    verifyNoInteractions(repository);
  }

  @Test
  void animalGrantMustBeUnscoped() {
    var auth = authentication();
    when(repository.activeScopes(7L, "map.animal.view")).thenReturn(List.of("CLINIC:4"));
    assertThrows(AccessDeniedException.class, () -> animalAuthorization.requireAnimal(auth));

    when(repository.activeScopes(7L, "map.animal.view")).thenReturn(List.of(":"));
    assertDoesNotThrow(() -> animalAuthorization.requireAnimal(auth));
  }

  @Test
  void rejectsAuthenticationWithoutVerifiableAccountIdentity() {
    var auth = new UsernamePasswordAuthenticationToken("plain-principal", null, List.of());
    when(repository.activeScopes(0L, "map.human.view")).thenReturn(List.of(":"));

    assertThrows(
        AccessDeniedException.class,
        () -> authorization.requireHuman(auth, Geography.REGION, filter(null, null, null, null)));
  }

  private EpidemiologyFilterRequest filter(
      String municipality, String district, String uf, String region) {
    return new EpidemiologyFilterRequest(
        "DENG", 2026, null, null, null, municipality, district, uf, region);
  }

  private UsernamePasswordAuthenticationToken authentication() {
    var principal = details();
    return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
  }

  private UsernamePasswordAuthenticationToken authenticationWithRole(String role) {
    return authenticationWithRoles(role);
  }

  private UsernamePasswordAuthenticationToken authenticationWithRoles(String... roles) {
    var principal = details();
    return new UsernamePasswordAuthenticationToken(
        principal, null, java.util.Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList());
  }

  private VersionedUserDetails details() {
    User user = new User();
    user.setId(7L);
    user.setEmail("analyst@nss.test");
    user.setPassword("encoded");
    user.setAccountVersion(0L);
    return new VersionedUserDetails(user, List.of(), List.of("map.human.view"));
  }
}
