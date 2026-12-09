package com.example.nss.audit.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.audit.dto.mapper.AuditMapper;
import com.example.nss.audit.dto.request.AuditEventsRequest;
import com.example.nss.audit.dto.request.MyActivityRequest;
import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.repository.AuditRepository;
import com.example.nss.audit.security.AuditAuthorization;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class AuditQueryServiceTest {
  @Mock AuditRepository repository;
  @Mock AuditMapper mapper;
  @Spy AuditAuthorization authorization = new AuditAuthorization();
  @InjectMocks AuditQueryService service;

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void personalActivityRequestUsesTheAuthenticatedActor() {
    var request = new MyActivityRequest(" LOGIN ", 1, 10);
    var response = new AuditEventPageResponse(List.of(), 1, 10, 0, 0, false);
    when(repository.userId("person@nss.test")).thenReturn(7L);
    when(repository.countEvents(7L, "LOGIN")).thenReturn(0L);
    when(repository.pageEvents(7L, "LOGIN", 10, 10)).thenReturn(List.of());
    when(mapper.toPage(List.of(), 1, 10, 0)).thenReturn(response);

    authenticate(new UsernamePasswordAuthenticationToken("person@nss.test", null, List.of()));
    assertSame(response, service.page(request));

    verify(repository).pageEvents(7L, "LOGIN", 10, 10);
  }

  @Test
  void adminEventsRequestMaySelectAnotherActorOnlyForChief() {
    var request = new AuditEventsRequest(8L, null, 0, 20);
    var response = new AuditEventPageResponse(List.of(), 0, 20, 0, 0, false);
    when(repository.userId("chief@nss.test")).thenReturn(7L);
    when(repository.countEvents(8L, null)).thenReturn(0L);
    when(repository.pageEvents(8L, null, 20, 0)).thenReturn(List.of());
    when(mapper.toPage(List.of(), 0, 20, 0)).thenReturn(response);

    authenticate(
        new UsernamePasswordAuthenticationToken(
            "chief@nss.test", null, List.of(() -> "ROLE_CHEFE_GERAL")));
    assertSame(response, service.page(request));

    verify(repository).pageEvents(8L, null, 20, 0);
  }

  @Test
  void adminCannotSelectAuditEventsFromAnotherActor() {
    var request = new AuditEventsRequest(8L, null, 0, 20);
    authenticate(
        new UsernamePasswordAuthenticationToken(
            "admin@nss.test", null, List.of(() -> "ROLE_ADMINISTRADOR")));
    when(repository.userId("admin@nss.test")).thenReturn(7L);

    assertThrows(AccessDeniedException.class, () -> service.page(request));

    verify(repository, never()).countEvents(8L, null);
  }

  @Test
  void rejectsAnonymousContextBeforeResolvingAnActor() {
    authenticate(
        new AnonymousAuthenticationToken("key", "anonymous", List.of(() -> "ROLE_ANONYMOUS")));

    assertThrows(
        AccessDeniedException.class, () -> service.page(new MyActivityRequest(null, 0, 20)));

    verify(repository, never()).userId("anonymous");
    org.mockito.Mockito.verifyNoInteractions(mapper);
  }

  private void authenticate(org.springframework.security.core.Authentication authentication) {
    SecurityContextHolder.getContext().setAuthentication(authentication);
  }
}
