package com.example.nss.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.example.nss.shared.service.MailService;
import com.example.nss.user.dto.request.AccountInvitationRequest;
import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.FirstAccessToken;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.FirstAccessTokenRepository;
import com.example.nss.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class AdminUserServicePersistenceIT {
  @Autowired AdminUserService service;
  @Autowired UserRepository users;
  @Autowired FirstAccessTokenRepository tokens;

  @MockitoBean MailService mail;
  @MockitoBean StepUpProofService stepUpProofs;

  @org.junit.jupiter.api.BeforeEach
  void authenticateAdmin() {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("admin@nss.test", null, "ROLE_ADMIN"));
  }

  @org.junit.jupiter.api.AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void invitesSearchesAndDeactivatesAUserUsingPersistentState() {
    String email = "persistence-admin@nss.test";

    var invited = service.invite(new AccountInvitationRequest(email, AccountType.USER));

    User persisted = users.findByEmail(email).orElseThrow();
    FirstAccessToken invitation = tokens.findByUserId(persisted.getId()).orElseThrow();
    assertEquals(email, invited.email());
    assertEquals(AccountType.USER, persisted.getAccountType());
    assertEquals("PENDING", invitation.getStatus());
    assertEquals(true, invited.firstAccessPending());

    var page = service.search(email, 0, 10);
    assertEquals(1, page.items().stream().filter(item -> email.equals(item.email())).count());

    var deactivated = service.setActive(persisted.getId(), false);

    assertEquals(false, deactivated.active());
    assertEquals(false, users.findById(persisted.getId()).orElseThrow().isAtivo());
  }

  @Test
  void resetsPasswordByClearingCredentialsAndPersistingAResetInvitation() {
    String email = "persistence-reset@nss.test";
    service.invite(new AccountInvitationRequest(email, AccountType.USER));
    User persisted = users.findByEmail(email).orElseThrow();
    persisted.setPassword("old-password");
    users.save(persisted);

    service.resetPassword(persisted.getId(), "test-proof");

    User reset = users.findById(persisted.getId()).orElseThrow();
    FirstAccessToken invitation = tokens.findByUserId(persisted.getId()).orElseThrow();
    assertEquals(null, reset.getPassword());
    assertEquals("PASSWORD_RESET", invitation.getPurpose());
    assertEquals("PENDING", invitation.getStatus());
    verify(mail)
        .sendTemplateRequired(
            eq(email),
            eq(com.example.nss.shared.service.EmailTemplateCatalog.Key.PASSWORD_RESET),
            org.mockito.ArgumentMatchers.argThat(
                values -> values.get("actionUrl").contains("/redefinir-senha?token=")));
  }

  @Test
  void rejectsASecondInvitationForTheSamePersistentEmail() {
    String email = "persistence-duplicate@nss.test";
    service.invite(new AccountInvitationRequest(email, AccountType.USER));

    assertThrows(
        IllegalArgumentException.class,
        () -> service.invite(new AccountInvitationRequest(email.toUpperCase(), AccountType.USER)));

    assertNotNull(users.findByEmail(email).orElse(null));
  }
}
