package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.user.entity.UserAuthorizationSummary;
import com.example.nss.shared.exception.IdempotencyConflictException;
import com.example.nss.user.exception.LastChiefProtectedException;
import com.example.nss.user.repository.IdentityAuthorizationRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class IdentityAuthorizationServiceTest {
  private static final String KEY = "7d350362-c99e-4ee1-9fe8-39f74d62e514";
  private static final long TARGET = 12L;
  private static final long ACTOR = 3L;

  @Mock private IdentityAuthorizationRepository repository;
  @Mock private UserService users;
  @InjectMocks private IdentityAuthorizationService service;

  @Test
  void rejectsMalformedIdempotencyKey() {
    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", "bad-key"));
  }

  @Test
  void replaysCompletedRoleAssignmentWithoutReauthorizing() {
    when(repository.idempotency(ACTOR, "role:assign:" + TARGET, UUID.fromString(KEY)))
        .thenReturn(
            Optional.of(
                new IdentityAuthorizationRepository.IdempotencyEntry(
                    "2e9e98a896bae5889e47e180e08cd0982878085db34b4b74ac6d83ac2aaf2cc4",
                    "COMPLETED")));
    UserAuthorizationSummary summary = summary();
    when(repository.summary(TARGET)).thenReturn(summary);

    assertEquals(summary, service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));

    verify(repository, never()).mayMutateRoles(ACTOR);
    verify(repository, never()).insertIdempotency(anyLong(), anyString(), any(), anyString());
  }

  @Test
  void rejectsRoleMutationWithoutPermission() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));
  }

  @Test
  void assignsAuthorizedNonAdministrativeRole() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo")).thenReturn(1);
    when(repository.summary(TARGET)).thenReturn(summary());

    assertEquals(summary(), service.assignRole(TARGET, ACTOR, "analista_dados", " motivo ", KEY));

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
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));
  }

  @Test
  void chiefRoleRequiresChiefActor() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.isChief(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignRole(TARGET, ACTOR, "CHEFE_GERAL", "motivo", KEY));
  }

  @Test
  void protectsTheLastChiefRole() {
    claim("role:revoke:" + TARGET + ":CHEFE_GERAL");
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.isChief(ACTOR)).thenReturn(true);
    when(repository.activeChiefCount()).thenReturn(1L);

    assertThrows(
        LastChiefProtectedException.class,
        () -> service.revokeRole(TARGET, ACTOR, "CHEFE_GERAL", "motivo", KEY));
  }

  @Test
  void revokesAuthorizedNonChiefRole() {
    String route = "role:revoke:" + TARGET + ":ANALISTA_DADOS";
    claim(route);
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.revokeRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo")).thenReturn(1);
    when(repository.summary(TARGET)).thenReturn(summary());

    assertEquals(summary(), service.revokeRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));

    verify(repository).audit(ACTOR, TARGET, "ROLE_REVOKED", "ROLE", "ANALISTA_DADOS", "motivo");
    verify(repository).complete(ACTOR, route, UUID.fromString(KEY));
  }

  @Test
  void rejectsUnknownGrantPermission() {
    claim("grant:assign:" + TARGET);

    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignGrant(TARGET, ACTOR, "map.secret.view", "motivo", null, KEY));
  }

  @Test
  void restrictsAgentGrantToAnimalMapAndSharedActiveClinic() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.isActiveClinicMember(ACTOR, clinic)).thenReturn(true);
    when(repository.isActiveClinicMember(TARGET, clinic)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, ACTOR, "map.animal.view", "motivo", clinic, KEY));
  }

  @Test
  void allowsAuthorizedAgentToGrantAnimalMapWithinSharedClinic() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);
    when(repository.isActiveClinicMember(ACTOR, clinic)).thenReturn(true);
    when(repository.isActiveClinicMember(TARGET, clinic)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.summary(TARGET)).thenReturn(summary());

    service.assignGrant(TARGET, ACTOR, " MAP.ANIMAL.VIEW ", " motivo ", clinic, KEY);

    verify(repository).assignGrant(TARGET, ACTOR, "map.animal.view", clinic, "motivo");
    verify(repository).complete(ACTOR, "grant:assign:" + TARGET, UUID.fromString(KEY));
  }

  @Test
  void allowsNonAgentToGrantHumanMapWithoutClinicScope() {
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(false);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.summary(TARGET)).thenReturn(summary());

    service.assignGrant(TARGET, ACTOR, " MAP.HUMAN.VIEW ", "motivo", null, KEY);

    verify(repository).assignGrant(TARGET, ACTOR, "map.human.view", null, "motivo");
  }

  @Test
  void rejectsHumanMapGrantFromAnAgent() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, ACTOR, "map.human.view", "motivo", clinic, KEY));
  }

  @Test
  void rejectsGrantRevocationWithoutAuthority() {
    claim("grant:revoke:" + TARGET + ":map.human.view:null");
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(false);

    assertThrows(
        AccessDeniedException.class,
        () -> service.revokeGrant(TARGET, ACTOR, "map.human.view", "motivo", KEY));
  }

  @Test
  void revokesGrantWithinItsClinicScope() {
    UUID clinic = UUID.fromString("c998de5b-102d-4297-b532-94f07e827c1b");
    String route = "grant:revoke:" + TARGET + ":MAP.ANIMAL.VIEW:" + clinic;
    claim(route);
    when(repository.mayRevokeGrant(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(true);
    when(repository.revokeGrant(TARGET, ACTOR, "map.animal.view", "motivo", clinic)).thenReturn(1);
    when(repository.summary(TARGET)).thenReturn(summary());

    assertEquals(
        summary(), service.revokeGrant(TARGET, ACTOR, "MAP.ANIMAL.VIEW", " motivo ", clinic, KEY));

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
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));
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
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));
  }

  @Test
  void rejectsWhenIdempotencyInsertLosesRace() {
    String route = "role:assign:" + TARGET;
    when(repository.idempotency(ACTOR, route, UUID.fromString(KEY))).thenReturn(Optional.empty());
    when(repository.insertIdempotency(eq(ACTOR), eq(route), eq(UUID.fromString(KEY)), anyString()))
        .thenReturn(false);

    assertThrows(
        IdempotencyConflictException.class,
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));
  }

  @Test
  void rejectsRoleAssignmentWhenTargetDoesNotExist() {
    claim();
    when(repository.mayMutateRoles(ACTOR)).thenReturn(true);
    when(repository.lockTarget(TARGET)).thenReturn(false);

    assertThrows(
        IllegalArgumentException.class,
        () -> service.assignRole(TARGET, ACTOR, "ANALISTA_DADOS", "motivo", KEY));
  }

  @Test
  void rejectsGrantForAgentWithoutClinicScope() {
    claim("grant:assign:" + TARGET);
    when(repository.isActiveAgent(ACTOR)).thenReturn(true);

    assertThrows(
        AccessDeniedException.class,
        () -> service.assignGrant(TARGET, ACTOR, "map.animal.view", "motivo", null, KEY));
  }

  private void claim() {
    claim("role:assign:" + TARGET);
  }

  private void claim(String route) {
    when(repository.idempotency(ACTOR, route, UUID.fromString(KEY))).thenReturn(Optional.empty());
    when(repository.insertIdempotency(eq(ACTOR), eq(route), eq(UUID.fromString(KEY)), anyString()))
        .thenReturn(true);
  }

  private UserAuthorizationSummary summary() {
    return new UserAuthorizationSummary(
        TARGET, "Ana", "ana@example.test", List.of(), List.of(), 1L, true, List.of());
  }
}
