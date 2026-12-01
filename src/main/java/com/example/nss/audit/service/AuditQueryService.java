package com.example.nss.audit.service;

import com.example.nss.audit.dto.mapper.AuditMapper;
import com.example.nss.audit.dto.request.AuditEventsRequest;
import com.example.nss.audit.dto.request.MyActivityRequest;
import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.dto.response.AuditEventResponse;
import com.example.nss.audit.repository.AuditRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditQueryService {
  private final AuditRepository repository;
  private final AuditMapper mapper;

  public AuditEventPageResponse page(
      AuditEventsRequest request, String principal, boolean chief) {
    return page(request.actorId(), request.action(), request.page(), request.size(), principal, chief);
  }

  public AuditEventPageResponse page(MyActivityRequest request, String principal) {
    return page(null, request.action(), request.page(), request.size(), principal, false);
  }

  private AuditEventPageResponse page(
      Long requestedActor, String action, int page, int size, String principal, boolean chief) {
    if (page < 0 || size < 1 || size > 20)
      throw new IllegalArgumentException("page/size inválidos");
    long actor = repository.userId(principal);
    long target = chief && requestedActor != null ? requestedActor : actor;
    String event = action == null || action.isBlank() ? null : action.trim();
    long total = repository.countEvents(target, event);
    List<AuditEventResponse> items =
        repository.pageEvents(target, event, size, page * size).stream()
            .map(mapper::toResponse)
            .toList();
    return mapper.toPage(items, page, size, total);
  }
}
