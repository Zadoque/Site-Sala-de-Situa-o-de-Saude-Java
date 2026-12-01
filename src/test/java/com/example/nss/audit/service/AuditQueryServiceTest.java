package com.example.nss.audit.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.audit.dto.mapper.AuditMapper;
import com.example.nss.audit.dto.request.AuditEventsRequest;
import com.example.nss.audit.dto.request.MyActivityRequest;
import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.repository.AuditRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditQueryServiceTest {
  @Mock AuditRepository repository;
  @Mock AuditMapper mapper;
  @InjectMocks AuditQueryService service;

  @Test
  void personalActivityRequestUsesTheAuthenticatedActor() {
    var request = new MyActivityRequest(" LOGIN ", 1, 10);
    var response = new AuditEventPageResponse(List.of(), 1, 10, 0, 0, false);
    when(repository.userId("person@nss.test")).thenReturn(7L);
    when(repository.countEvents(7L, "LOGIN")).thenReturn(0L);
    when(repository.pageEvents(7L, "LOGIN", 10, 10)).thenReturn(List.of());
    when(mapper.toPage(List.of(), 1, 10, 0)).thenReturn(response);

    assertSame(response, service.page(request, "person@nss.test"));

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

    assertSame(response, service.page(request, "chief@nss.test", true));

    verify(repository).pageEvents(8L, null, 20, 0);
  }
}
