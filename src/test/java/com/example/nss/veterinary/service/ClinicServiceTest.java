package com.example.nss.veterinary.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.nss.shared.security.token.TokenGenerator;
import com.example.nss.veterinary.dto.mapper.ClinicMapper;
import com.example.nss.veterinary.dto.request.ClinicCreateRequest;
import com.example.nss.veterinary.entity.ClinicView;
import com.example.nss.veterinary.exception.ClinicVersionConflictException;
import com.example.nss.veterinary.repository.ClinicRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

class ClinicServiceTest {
  private static final ClinicMapper MAPPER = Mappers.getMapper(ClinicMapper.class);

  private final ClinicRepository repository = mock(ClinicRepository.class);
  private final TokenGenerator tokenGenerator = bytes -> java.util.Arrays.fill(bytes, (byte) 7);
  private final ClinicService service = new ClinicService(repository, tokenGenerator, MAPPER);

  ClinicServiceTest() {
    ReflectionTestUtils.setField(
        service, "outboxPayloadSecret", "test-secret-which-is-long-enough");
  }

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void validatesPageBoundsAndRequiresVeterinaryRole() {
    assertThrows(IllegalArgumentException.class, () -> service.page(-1, 10));
    assertThrows(IllegalArgumentException.class, () -> service.page(0, 61));
    authenticate("person", "ROLE_USER");
    assertThrows(AccessDeniedException.class, () -> service.page(0, 10));
    verifyNoInteractions(repository);
  }

  @Test
  void pagesBroadManagersAndScopedRepresentatives() {
    authenticate("admin", "ROLE_ADMINISTRADOR");
    when(repository.userId("admin")).thenReturn(1L);
    when(repository.count(1L, true)).thenReturn(1L);
    when(repository.page(1L, true, 10, 20L)).thenReturn(List.of(view()));
    assertEquals(1L, service.page(2, 10).totalElements());

    authenticate("rep", "ROLE_REPRESENTANTE_CLINICA");
    when(repository.userId("rep")).thenReturn(2L);
    when(repository.count(2L, false)).thenReturn(0L);
    when(repository.page(2L, false, 10, 0L)).thenReturn(List.of());
    assertEquals(0L, service.page(0, 10).totalElements());
  }

  @Test
  void restrictsFindToActiveMembersUnlessBroadRole() {
    UUID id = UUID.randomUUID();
    authenticate("rep", "ROLE_REPRESENTANTE_CLINICA");
    when(repository.userId("rep")).thenReturn(2L);
    when(repository.isActiveMember(id, 2L)).thenReturn(false);
    assertThrows(AccessDeniedException.class, () -> service.find(id));
    when(repository.isActiveMember(id, 2L)).thenReturn(true);
    when(repository.find(id, 2L, false))
        .thenReturn(new ClinicView(id, "Clinic", "3301009", "ACTIVE", "Street", 1L));
    assertEquals(id, service.find(id).id());
  }

  @Test
  void changesStatusRevokesMembersAndRejectsStaleVersions() {
    UUID id = UUID.randomUUID();
    authenticate("admin", "ROLE_ADMINISTRADOR");
    when(repository.changeStatus(id, "INACTIVE", "reason", 3L)).thenReturn(1);
    when(repository.userId("admin")).thenReturn(1L);
    when(repository.find(id, 1L, true)).thenReturn(view());
    service.changeStatus(id, "INACTIVE", " reason ", "\"3\"");
    verify(repository).revokeClinicMembers(id);
    assertThrows(
        ClinicVersionConflictException.class, () -> service.changeStatus(id, "ACTIVE", "x", "bad"));
    when(repository.changeStatus(id, "ACTIVE", "x", 9L)).thenReturn(0);
    assertThrows(
        ClinicVersionConflictException.class, () -> service.changeStatus(id, "ACTIVE", "x", "9"));
  }

  @Test
  void checksManagerRolesAndOptimisticUpdatesForMembership() {
    UUID id = UUID.randomUUID();
    authenticate("admin", "ROLE_ADMINISTRADOR");
    when(repository.userId("admin")).thenReturn(1L);
    when(repository.assignAgent(id, 2L, 1L)).thenReturn(1);
    service.assignAgent(id, 2L, "reason");
    when(repository.revokeAgent(id, 2L)).thenReturn(0);
    assertThrows(ClinicVersionConflictException.class, () -> service.revokeAgent(id, 2L));

    authenticate("epi", "ROLE_AGENTE_EPIDEMIOLOGICO");
    when(repository.userId("epi")).thenReturn(3L);
    when(repository.isActiveMember(id, 3L)).thenReturn(false);
    assertThrows(AccessDeniedException.class, () -> service.revokeMember(id, 2L));
    when(repository.isActiveMember(id, 3L)).thenReturn(true);
    when(repository.revokeAgent(id, 2L)).thenReturn(1);
    service.revokeMember(id, 2L);
  }

  @Test
  void rejectsInvalidInviteKeysAndNonmemberManagers() {
    UUID id = UUID.randomUUID();
    authenticate("epi", "ROLE_AGENTE_EPIDEMIOLOGICO");
    when(repository.userId("epi")).thenReturn(3L);
    when(repository.isBroadManager(3L)).thenReturn(false);
    when(repository.isActiveMember(id, 3L)).thenReturn(false);
    assertThrows(
        AccessDeniedException.class,
        () -> service.invite(id, "a@b.test", "reason", UUID.randomUUID().toString()));
    when(repository.isActiveMember(id, 3L)).thenReturn(true);
    assertThrows(
        IllegalArgumentException.class, () -> service.invite(id, "a@b.test", "reason", "bad"));
  }

  @Test
  void replaysMatchingInvitesAndRejectsChangedPayloads() {
    UUID id = UUID.randomUUID(), key = UUID.randomUUID();
    authenticate("admin", "ROLE_ADMINISTRADOR");
    when(repository.userId("admin")).thenReturn(1L);
    when(repository.isBroadManager(1L)).thenReturn(true);
    when(repository.isActiveMember(id, 1L)).thenReturn(false);
    when(repository.claimIdempotency(eq(1L), contains("invitations"), eq(key), anyString()))
        .thenReturn(false);
    when(repository.completedIdempotencyFingerprint(eq(1L), contains("invitations"), eq(key)))
        .thenReturn(null);
    assertThrows(
        com.example.nss.shared.exception.IdempotencyConflictException.class,
        () -> service.invite(id, "a@b.test", "reason", key.toString()));
    when(repository.completedIdempotencyFingerprint(eq(1L), contains("invitations"), eq(key)))
        .thenReturn(org.mockito.ArgumentMatchers.argThat(s -> s != null && s.length() == 64));
    assertThrows(
        com.example.nss.shared.exception.IdempotencyConflictException.class,
        () -> service.invite(id, "a@b.test", "changed", key.toString()));
  }

  @Test
  void createsInvitationAndCompletesIdempotencyAfterEnqueue() {
    UUID id = UUID.randomUUID(), key = UUID.randomUUID();
    authenticate("admin", "ROLE_ADMINISTRADOR");
    when(repository.userId("admin")).thenReturn(1L);
    when(repository.isBroadManager(1L)).thenReturn(true);
    when(repository.claimIdempotency(eq(1L), contains("invitations"), eq(key), anyString()))
        .thenReturn(true);
    when(repository.createInvitation(
            any(), eq(id), eq("User@Example.test"), anyString(), eq(1L), eq(" reason ")))
        .thenReturn(1);
    when(repository.clinicName(id)).thenReturn("Clinic");

    service.invite(id, " User@Example.test ", " reason ", key.toString());

    verify(repository).enqueueInvitation(any(), eq("User@Example.test"), anyString(), eq("Clinic"));
    verify(repository).completeIdempotency(eq(1L), contains("invitations"), eq(key), isNull());
  }

  @Test
  void replaysIdenticalCompletedInviteWithoutSendingAnotherMessage() {
    UUID id = UUID.randomUUID(), key = UUID.randomUUID();
    authenticate("admin", "ROLE_ADMINISTRADOR");
    when(repository.userId("admin")).thenReturn(1L);
    when(repository.isBroadManager(1L)).thenReturn(true);
    when(repository.claimIdempotency(eq(1L), contains("invitations"), eq(key), anyString()))
        .thenReturn(false);
    when(repository.completedIdempotencyFingerprint(eq(1L), contains("invitations"), eq(key)))
        .thenReturn(sha256(id + "\u0000user@example.test\u0000reason"));

    service.invite(id, " User@Example.test ", " reason ", key.toString());

    verify(repository, never())
        .createInvitation(any(), any(), anyString(), anyString(), anyLong(), any());
    verify(repository, never()).enqueueInvitation(any(), anyString(), anyString(), anyString());
  }

  @Test
  void acceptsInvitationAndReplaysSameAcceptance() {
    UUID id = UUID.randomUUID(), invitationId = UUID.randomUUID(), key = UUID.randomUUID();
    authenticate("rep", "ROLE_REPRESENTANTE_CLINICA");
    when(repository.userId("rep")).thenReturn(2L);
    when(repository.claimIdempotency(eq(2L), anyString(), eq(key), anyString())).thenReturn(true);
    when(repository.lockInvitation(sha256("token"), "rep"))
        .thenReturn(new ClinicRepository.ClinicInvitation(invitationId, id, 3L));
    when(repository.find(id, 2L, false))
        .thenReturn(new ClinicView(id, "Clinic", "3301009", "ACTIVE", "Street", 1L));
    assertEquals(id, service.acceptInvitation("token", key.toString()).id());
    verify(repository).acceptInvitation(any(), eq(2L));
    verify(repository).completeIdempotency(eq(2L), anyString(), eq(key), eq(id));

    when(repository.claimIdempotency(eq(2L), anyString(), eq(key), anyString())).thenReturn(false);
    when(repository.completedIdempotencyFingerprint(eq(2L), anyString(), eq(key)))
        .thenReturn(sha256("token"));
    when(repository.completedIdempotencyResource(eq(2L), anyString(), eq(key))).thenReturn(id);
    assertEquals(id, service.acceptInvitation("token", key.toString()).id());
    verify(repository, times(1)).acceptInvitation(any(), eq(2L));
  }

  @Test
  void acceptsOnlyAuthenticatedUsersWithValidInvitationAndIdempotency() {
    authenticate("rep", "ROLE_REPRESENTANTE_CLINICA");
    UUID key = UUID.randomUUID();
    when(repository.userId("rep")).thenReturn(2L);
    when(repository.claimIdempotency(eq(2L), anyString(), eq(key), anyString())).thenReturn(true);
    when(repository.lockInvitation(anyString(), eq("rep"))).thenReturn(null);
    assertThrows(
        AccessDeniedException.class, () -> service.acceptInvitation("expired", key.toString()));
    assertThrows(IllegalArgumentException.class, () -> service.acceptInvitation("expired", "bad"));
  }

  @Test
  void createsClinicAfterAuthorization() {
    authenticate("epi", "ROLE_AGENTE_EPIDEMIOLOGICO");
    when(repository.userId("epi")).thenReturn(3L);
    when(repository.find(any(UUID.class), eq(3L), eq(true))).thenReturn(view());
    var request =
        new ClinicCreateRequest(" Clinic ", "3301009", "28000000", "street", null, " source ");
    assertNotNull(service.create(request));
  }

  private ClinicView view() {
    return new ClinicView(UUID.randomUUID(), "Clinic", "3301009", "ACTIVE", "Street", 1L);
  }

  private String sha256(String value) {
    try {
      return java.util.HexFormat.of()
          .formatHex(
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private void authenticate(String name, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken(name, null, role));
  }
}
