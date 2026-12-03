package com.example.nss.audit.service;

import com.example.nss.audit.dto.mapper.AuditMapper;
import com.example.nss.audit.dto.request.AuditEventsRequest;
import com.example.nss.audit.dto.request.MyActivityRequest;
import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.dto.response.AuditEventResponse;
import com.example.nss.audit.repository.AuditRepository;
import com.example.nss.audit.security.AuditAuthorization;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditQueryService {
  private final AuditRepository repository;
  private final AuditMapper mapper;
  private final AuditAuthorization authorization;

  @PreAuthorize("hasAnyRole('ADMINISTRADOR','CHEFE_GERAL')")
  public AuditEventPageResponse page(AuditEventsRequest request) {
    Authentication authentication = authenticated();
    authorization.requireAuditRole(authentication);
    long actor = repository.userId(authentication.getName());
    long target = authorization.targetActor(authentication, actor, request.actorId());
    return page(target, request.action(), request.page(), request.size());
  }

  @PreAuthorize("isAuthenticated()")
  public AuditEventPageResponse page(MyActivityRequest request) {
    Authentication authentication = authenticated();
    long actor = repository.userId(authentication.getName());
    return page(actor, request.action(), request.page(), request.size());
  }

  private Authentication authenticated() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    authorization.requireAuthenticated(authentication);
    return authentication;
  }

  private AuditEventPageResponse page(long target, String action, int page, int size) {
    if (page < 0 || size < 1 || size > 20)
      throw new IllegalArgumentException("page/size inválidos");
    String event = action == null || action.isBlank() ? null : action.trim();
    long total = repository.countEvents(target, event);
    List<AuditEventResponse> items =
        repository.pageEvents(target, event, size, (long) page * size).stream()
            .map(mapper::toResponse)
            .toList();
    return mapper.toPage(items, page, size, total);
  }
}
