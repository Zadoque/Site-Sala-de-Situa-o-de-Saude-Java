package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.response.UserSummaryResponse;
import com.example.nss.user.entity.User;
import com.example.nss.user.exception.LastChiefProtectedException;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.user.repository.IdentityAuthorizationRepository;
import com.example.nss.user.repository.IdentityAuthorizationRepository.AuthorizationSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class IdentityAuthorizationServiceTest {
  private static final String KEY = "7d350362-c99e-4ee1-9fe8-39f74d62e514";
  private static final long TARGET = 12L;
  private static final long ACTOR = 3L;

  @Mock private IdentityAuthorizationRepository repository;
  @Mock private UserService users;
  @Mock private StepUpProofService stepUpProofs;
  @Mock private UserMapper mapper;
  @InjectMocks private IdentityAuthorizationService service;

  @BeforeEach
  void authenticateActor() {
    User actor = new User();
    actor.setId(ACTOR);
    when(users.entityByEmail("actor@example.test")).thenReturn(actor);
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("actor@example.test", "n/a", "ROLE_ADMINISTRADOR"));
    lenient().when(users.entityByEmail("actor@example.test")).thenReturn(actor);
    lenient().when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    lenient().when(repository.hasActiveCommonRole(TARGET)).thenReturn(true);
    lenient().when(repository.isChief(ACTOR)).thenReturn(true);
    AuthorizationSummary projection = projection();
    lenient().when(repository.summary(TARGET)).thenReturn(projection);
    lenient().when(mapper.toUserSummaryResponse(projection)).thenReturn(summary());
  }

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void rejectsMalformedIdempotencyKey() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", "bad-key", "proof"));
  }

  @Test
  void replaysCompletedRoleAssignmentAfterReauthorizing() {
    when(repository.idempotency(ACTOR, "role:assign:" + TARGET, UUID.fromString(KEY)))
        .thenReturn(
            Optional.of(
                new IdentityAuthorizationRepository.IdempotencyEntry(
                    "2e9e98a896bae5889e47e180e08cd0982878085db34b4b74ac6d83ac2aaf2cc4",
                    "COMPLETED")));
    assertEquals(summary(), service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));

    verify(repository).mayMutateRoles(ACTOR);
    verify(repository, never()).insertIdempotency(anyLong(), anyString(), any(), anyString());
  }

  @Test
  void rejectsRoleMutationWithoutPermission() {
    when(repository.mayMutateRoles(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));
  }

  @Test
  void requiresCommonRoleBeforeAssigningAnyOtherRole() {
    when(repository.hasActiveCommonRole(TARGET)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));

    verify(repository, never()).idempotency(anyLong(), anyString(), any());
    verify(repository, never()).assignRole(anyLong(), anyLong(), anyString(), anyString());
  }

  @Test
  void requiresStepUpInsideRoleUseCasesBeforeIdempotencyOrMutation() {
    org.mockito.Mockito.doThrow(new StepUpRequiredException())
        .when(stepUpProofs)
        .requireValid(eq("invalid"), any(User.class));

    assertThrows(
        StepUpRequiredException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "invalid"));
    assertThrows(
        StepUpRequiredException.class,
        () -> service.revokeRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "invalid"));

    verify(repository, never()).idempotency(anyLong(), anyString(), any());
    verify(repository, never()).assignRole(anyLong(), anyLong(), anyString(), anyString());
    verify(repository, never()).revokeRole(anyLong(), anyLong(), anyString(), anyString());
  }

  @Test
  void assignsAuthorizedNonAdministrativeRole() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo")).thenReturn(1);

    assertEquals(summary(), service.assignRole(TARGET, "analista_dados", " motivo ", KEY, "proof"));

    verify(repository).audit(ACTOR, TARGET, "ROLE_ASSIGNED", "ROLE", "analista_dados", "motivo");
    verify(repository).complete(ACTOR, "role:assign:" + TARGET, UUID.fromString(KEY));
  }

  @Test
  void rejectsRoleAssignmentWhenRepositoryReportsNoChange() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo")).thenReturn(0);

    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));
  }

  @Test
  void chiefRoleRequiresChiefActor() {
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.isChief(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignRole(TARGET, "CHEFE_GERAL", "motivo", KEY, "proof"));
  }

  @Test
  void protectsTheLastChiefRole() {
    claim("role:revoke:" + TARGET + ":CHEFE_GERAL");
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.isChief(ACTOR)).thenReturn(true);
    when(repository.activeChiefCount()).thenReturn(1L);

    assertThrows(
        LastChiefProtectedException.class,
        () -> service.revokeRole(TARGET, "CHEFE_GERAL", "motivo", KEY, "proof"));
  }

  @Test
  void revokesAuthorizedNonChiefRole() {
    String route = "role:revoke:" + TARGET + ":ANALISTA_DADOS";
    claim(route);
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.revokeRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo")).thenReturn(1);

    assertEquals(summary(), service.revokeRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));

    verify(repository).audit(ACTOR, TARGET, "ROLE_REVOKED", "ROLE", "ANALISTA_DADOS", "motivo");
    verify(repository).complete(ACTOR, route, UUID.fromString(KEY));
  }

  @Test
  void rejectsUnknownGrantPermission() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignGrant(TARGET, "map.secret.view", "motivo", null, KEY));
  }

  @Test
  void restrictsAgentGrantToAnimalMapAndSharedActiveClinic() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.isActiveClinicMember(ACTOR, clinic)).thenReturn(true);
    when(repository.isActiveClinicMember(TARGET, clinic)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, "map.animal.view", "motivo", clinic, KEY));
  }

  @Test
  void allowsAuthorizedAgentToGrantAnimalMapWithinSharedClinic() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.isActiveClinicMember(ACTOR, clinic)).thenReturn(true);
    when(repository.isActiveClinicMember(TARGET, clinic)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);

    service.assignGrant(TARGET, " MAP.ANIMAL.VIEW ", " motivo ", clinic, KEY);

    verify(repository).assignGrant(TARGET, ACTOR, "map.animal.view", clinic, "motivo");
    verify(repository).complete(ACTOR, "grant:assign:" + TARGET, UUID.fromString(KEY));
  }

  @Test
  void allowsNonAgentToGrantHumanMapWithoutClinicScope() {
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(false);
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);

    service.assignGrant(TARGET, " MAP.HUMAN.VIEW ", "motivo", null, KEY);

    verify(repository).assignGrant(TARGET, ACTOR, "map.human.view", null, "motivo");
  }

  @Test
  void rejectsHumanMapGrantFromAnAgent() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, "map.human.view", "motivo", clinic, KEY));
  }

  @Test
  void rejectsGrantRevocationWithoutAuthority() {
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.revokeGrant(TARGET, "map.human.view", "motivo", null, KEY));
  }

  @Test
  void allowsAgentToRevokeAnimalGrantWithinSharedActiveClinic() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    String route = "grant:revoke:" + TARGET + ":map.animal.view:" + clinic;
    claim(route);
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(false);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.isActiveClinicMember(ACTOR, clinic)).thenReturn(true);
    when(repository.isActiveClinicMember(TARGET, clinic)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.revokeGrant(TARGET, ACTOR, "map.animal.view", "motivo", clinic)).thenReturn(1);

    assertEquals(summary(), service.revokeGrant(TARGET, "map.animal.view", "motivo", clinic, KEY));

    verify(repository).revokeGrant(TARGET, ACTOR, "map.animal.view", "motivo", clinic);
    verify(repository).complete(ACTOR, route, UUID.fromString(KEY));
  }

  @Test
  void rejectsAgentRevokingGrantOutsideSharedActiveClinicBeforeIdempotency() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(false);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.isActiveClinicMember(ACTOR, clinic)).thenReturn(true);
    when(repository.isActiveClinicMember(TARGET, clinic)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.revokeGrant(TARGET, "map.human.view", "motivo", clinic, KEY));
    assertThrows(
        AccessDeniedException.class,
        () -> service.revokeGrant(TARGET, "map.animal.view", "motivo", clinic, KEY));

    verify(repository, never()).idempotency(anyLong(), anyString(), any());
    verify(repository, never()).revokeGrant(anyLong(), anyLong(), anyString(), anyString(), any());
  }

  @Test
  void revokesGrantWithinItsClinicScope() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    String route = "grant:revoke:" + TARGET + ":MAP.ANIMAL.VIEW:" + clinic;
    claim(route);
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.revokeGrant(TARGET, ACTOR, "map.animal.view", "motivo", clinic)).thenReturn(1);

    assertEquals(
        summary(), service.revokeGrant(TARGET, "MAP.ANIMAL.VIEW", " motivo ", clinic, KEY));

    verify(repository).audit(ACTOR, TARGET, "GRANT_REVOKED", "GRANT", "MAP.ANIMAL.VIEW", "motivo");
    verify(repository).complete(ACTOR, route, UUID.fromString(KEY));
  }

  @Test
  void rejectsReplayWithDifferentRequestFingerprint() {
    when(repository.idempotency(ACTOR, "role:assign:" + TARGET, UUID.fromString(KEY)))
        .thenReturn(
            Optional.of(
                new IdentityAuthorizationRepository.IdempotencyEntry("other", "COMPLETED")));

    assertThrows(
        IdempotencyConflictException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));
  }

  @Test
  void rejectsAnIdempotencyKeyThatIsStillProcessing() {
    when(repository.idempotency(ACTOR, "role:assign:" + TARGET, UUID.fromString(KEY)))
        .thenReturn(
            Optional.of(
                new IdentityAuthorizationRepository.IdempotencyEntry(
                    "2e9e98a896bae5889e47e180e08cd0982878085db34b4b74ac6d83ac2aaf2cc4",
                    "PROCESSING")));

    assertThrows(
        IdempotencyConflictException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));
  }

  @Test
  void rejectsWhenIdempotencyInsertLosesRace() {
    String route = "role:assign:" + TARGET;
    when(repository.idempotency(ACTOR, route, UUID.fromString(KEY))).thenReturn(Optional.empty());
    when(repository.insertIdempotency(eq(ACTOR), eq(route), eq(UUID.fromString(KEY)), anyString()))
        .thenReturn(false);

    assertThrows(
        IdempotencyConflictException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));
  }

  @Test
  void rejectsRoleAssignmentWhenTargetDoesNotExist() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(false);

    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignRole(TARGET, "ANALISTA_DADOS", "motivo", KEY, "proof"));
  }

  @Test
  void rejectsGrantForAgentWithoutClinicScope() {
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, "map.animal.view", "motivo", null, KEY));
  }

  @Test
  void rejectsGrantFromActorWithoutAdminOrAgentAuthorityBeforeIdempotencyLookup() {
    when(repository.isActiveAgent(ACTOR)).thenReturn(false);
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, "map.human.view", "motivo", null, KEY));

    verify(repository, never()).idempotency(anyLong(), anyString(), any());
    verify(repository, never()).assignGrant(anyLong(), anyLong(), anyString(), any(), anyString());
  }

  @Test
  void adminWhoAlsoHasAgentRoleKeepsAdministrativeGrantScope() {
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(true);
    claim("grant:assign:" + TARGET);
    when(repository.lockTarget(TARGET)).thenReturn(true);

    service.assignGrant(TARGET, "map.human.view", "motivo", null, KEY);

    verify(repository).assignGrant(TARGET, ACTOR, "map.human.view", null, "motivo");
  }

  @Test
  void deniesDirectServiceCallWithoutAuthenticatedActor() {
    SecurityContextHolder.clearContext();

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, "map.human.view", "motivo", null, KEY));

    verify(repository, never()).idempotency(anyLong(), anyString(), any());
    verify(repository, never()).assignGrant(anyLong(), anyLong(), anyString(), any(), anyString());
  }

  private void claim() {
    claim("role:assign:" + TARGET);
  }

  private void claim(String route) {
    when(repository.idempotency(ACTOR, route, UUID.fromString(KEY))).thenReturn(Optional.empty());
    when(repository.insertIdempotency(eq(ACTOR), eq(route), eq(UUID.fromString(KEY)), anyString()))
        .thenReturn(true);
  }

  private AuthorizationSummary projection() {
    return new AuthorizationSummary(
        TARGET, "Ana", "ana@example.test", List.of(), List.of(), 1L, true, List.of());
  }

  private UserSummaryResponse summary() {
    return new UserSummaryResponse(
        TARGET, "Ana", "ana@example.test", List.of(), List.of(), 1L, true, List.of());
  }
}
