package com.example.nss.audit.dto.mapper;

import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.dto.response.AuditEventResponse;
import com.example.nss.audit.repository.AuditEventProjection;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AuditMapper {
  public AuditEventResponse toResponse(AuditEventProjection event) {
    return new AuditEventResponse(
        event.id(),
        event.eventCode(),
        event.result(),
        event.resourceType(),
        event.resourceId(),
        event.occurredAt());
  }

  public AuditEventPageResponse toPage(
      List<AuditEventResponse> items, int page, int size, long total) {
    int pages = (int) Math.ceil(total / (double) size);
    return new AuditEventPageResponse(items, page, size, total, pages, page + 1 < pages);
  }
}
