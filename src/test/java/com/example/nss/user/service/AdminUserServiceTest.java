package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.user.dto.mapper.UserMapper;
import com.example.nss.user.dto.request.AccountInvitationRequest;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AdminUserServiceTest {
  private final UserRepository users = mock(UserRepository.class);
  private final FirstAccessService firstAccess = mock(FirstAccessService.class);
  private final RefreshSessionService refreshSessions = mock(RefreshSessionService.class);
  private final StepUpProofService stepUpProofs = mock(StepUpProofService.class);
  private final IdentityAuthorizationService authorization =
      mock(IdentityAuthorizationService.class);
  private final UserMapper mapper = org.mapstruct.factory.Mappers.getMapper(UserMapper.class);
  private final AdminUserService service =
      new AdminUserService(
          users, firstAccess, refreshSessions, stepUpProofs, mapper, authorization);

  @BeforeEach
  void authenticateAdmin() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken("admin@example.com", null, "ROLE_ADMINISTRADOR"));
  }

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void searchesWithoutTermUsingCappedPageSize() {
    User user = user(1L, "ana@example.com", AccountType.USER);
    when(users.findAll(any(org.springframework.data.domain.Pageable.class)))
        .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 60), 1));
    when(firstAccess.pending(user)).thenReturn(true);

    var page = service.search("  ", 0, 100);

    assertEquals(1, page.items().size());
    assertEquals(60, page.size());
    verify(users).findAll(any(org.springframework.data.domain.Pageable.class));
  }

  @Test
  void searchesWithTermAndMapsPendingInvitation() {
    User user = user(2L, "bruno@example.com", AccountType.ADMIN);
    when(users.findByNomeContainingIgnoreCaseOrEmailContainingIgnoreCase(
            eq("bruno"), eq("bruno"), any()))
        .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(1, 10), 11));
    when(firstAccess.pending(user)).thenReturn(false);

    var page = service.search("bruno", 1, 10);

    assertEquals("bruno@example.com", page.items().get(0).email());
    assertEquals(1, page.page());
  }

  @Test
  void invitesNormalizedEmailAndIssuesFirstAccess() {
    AccountInvitationRequest request =
        new AccountInvitationRequest("  NEW@Example.COM ", "USUARIO_COMUM");
    when(users.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
    when(users.save(any(User.class)))
        .thenAnswer(
            invocation -> {
              User invited = invocation.getArgument(0);
              invited.setId(3L);
              return invited;
            });

    String key = UUID.randomUUID().toString();
    var response =
        service.invite(new AccountInvitationRequest(request.email(), request.role()), key, "proof");

    assertEquals("new@example.com", response.email());
    var captor = org.mockito.ArgumentCaptor.forClass(User.class);
    org.mockito.Mockito.verify(users).save(captor.capture());
    User invited = captor.getValue();
    assertEquals("new@example.com", invited.getEmail());
    assertEquals(AccountType.USER, invited.getAccountType());
    assertEquals(true, invited.isAtivo());
    org.junit.jupiter.api.Assertions.assertNotNull(invited.getCreatedAt());
    org.junit.jupiter.api.Assertions.assertNotNull(invited.getUpdatedAt());
    verify(firstAccess).issueForAdmin(invited);
    verify(authorization)
        .assignRole(invited.getId(), "USUARIO_COMUM", "Administrative invitation", key, "proof");
  }

  @Test
  void rejectsDuplicateInvitation() {
    User existing = user(4L, "existing@example.com", AccountType.USER);
    when(users.findByEmailIgnoreCase("existing@example.com")).thenReturn(Optional.of(existing));

    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.invite(
                new AccountInvitationRequest("existing@example.com", "USUARIO_COMUM"),
                UUID.randomUUID().toString(),
                "proof"));
  }

  @Test
  void deactivatesUserAndRevokesSessions() {
    User user = user(5L, "user@example.com", AccountType.USER);
    when(users.findById(5L)).thenReturn(Optional.of(user));
    when(users.saveAndFlush(user)).thenReturn(user);
    when(firstAccess.pending(user)).thenReturn(false);

    var response = service.setActive(5L, false);

    assertEquals(false, user.isAtivo());
    assertEquals(false, response.active());
    verify(refreshSessions).revokeAllForUser(5L);
  }

  @Test
  void reactivationRevokesSessionsIssuedDuringDeactivation() {
    User user = user(15L, "returning@example.com", AccountType.USER);
    user.setAtivo(false);
    when(users.findById(15L)).thenReturn(Optional.of(user));
    when(users.saveAndFlush(user)).thenReturn(user);

    service.setActive(15L, true);

    assertEquals(true, user.isAtivo());
    verify(refreshSessions).revokeAllForUser(15L);
  }

  @Test
  void protectsActorButAccountTypeDoesNotProtectAnotherUserFromDeactivation() {
    User actor = user(6L, "admin@example.com", AccountType.ADMIN);
    when(users.findById(6L)).thenReturn(Optional.of(actor));
    when(users.saveAndFlush(actor)).thenReturn(actor);
    assertThrows(IllegalArgumentException.class, () -> service.setActive(6L, false));
    assertEquals(true, service.setActive(6L, true).active());

    User otherAdmin = user(7L, "other@example.com", AccountType.ADMIN);
    when(users.findById(7L)).thenReturn(Optional.of(otherAdmin));
    when(users.saveAndFlush(otherAdmin)).thenReturn(otherAdmin);
    assertEquals(false, service.setActive(7L, false).active());
  }

  @Test
  void resetsPasswordAndDelegatesInvitationOperations() {
    User user = user(8L, "reset@example.com", AccountType.USER);
    user.setPassword("old");
    user.setPasswordCreatedAt(java.time.Instant.now());
    when(users.findById(8L)).thenReturn(Optional.of(user));
    when(users.saveAndFlush(user)).thenReturn(user);

    service.resetPassword(8L, "proof");

    assertEquals(null, user.getPassword());
    assertEquals(null, user.getPasswordCreatedAt());
    verify(refreshSessions).revokeAllForUser(8L);
    verify(firstAccess).issuePasswordResetForAdmin(user);
  }

  @Test
  void rejectsOperationsForUnknownUsers() {
    when(users.findById(99L)).thenReturn(Optional.empty());

    assertThrows(IllegalArgumentException.class, () -> service.setActive(99L, false));
    assertThrows(IllegalArgumentException.class, () -> service.resetPassword(99L, "proof"));
  }

  @Test
  void delegatesInvitationListingRenewalAndCancellation() {
    var invitations =
        List.of(
            new com.example.nss.user.entity.InvitationView(
                1L, 2L, "a@nss.test", AccountType.USER, "PENDING", null, null));
    var renewed = invitations.getFirst();
    when(firstAccess.pendingInvitations()).thenReturn(invitations);
    when(firstAccess.renew(2L)).thenReturn(renewed);

    assertEquals("a@nss.test", service.invitations().getFirst().email());
    assertEquals("a@nss.test", service.renewInvitation(2L).email());
    service.cancelInvitation(2L);

    verify(firstAccess).cancel(2L);
  }

  @Test
  void deniesDirectNonAdminMutationBeforeStepUpOrRepositoryAccess() {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("user@example.com", null, "ROLE_USER"));

    assertThrows(AccessDeniedException.class, () -> service.resetPassword(8L, "invalid-proof"));

    org.mockito.Mockito.verifyNoInteractions(stepUpProofs);
    org.mockito.Mockito.verify(users, org.mockito.Mockito.never()).findById(8L);
  }

  @Test
  void requiresStepUpBeforeLoadingPasswordResetTarget() {
    org.mockito.Mockito.doThrow(new com.example.nss.user.exception.StepUpRequiredException())
        .when(stepUpProofs)
        .requireValid("invalid-proof", "admin@example.com");

    assertThrows(
        com.example.nss.user.exception.StepUpRequiredException.class,
        () -> service.resetPassword(8L, "invalid-proof"));

    org.mockito.Mockito.verify(users, org.mockito.Mockito.never()).findById(8L);
  }

  private static User user(Long id, String email, AccountType type) {
    User user = new User();
    user.setId(id);
    user.setEmail(email);
    user.setNome(email.substring(0, email.indexOf('@')));
    user.setAccountType(type);
    return user;
  }
}
