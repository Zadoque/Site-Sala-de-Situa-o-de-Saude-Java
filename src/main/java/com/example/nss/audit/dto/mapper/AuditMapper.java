package com.example.nss.audit.dto.mapper;

import com.example.nss.audit.dto.response.AuditEventPageResponse;
import com.example.nss.audit.dto.response.AuditEventResponse;
import com.example.nss.audit.repository.AuditEventRow;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AuditMapper {
  @Mapping(target = "action", source = "eventCode")
  @Mapping(target = "targetType", source = "resourceType")
  @Mapping(target = "targetId", source = "resourceId")
  AuditEventResponse toResponse(AuditEventRow event);

  default AuditEventPageResponse toPage(
      List<AuditEventResponse> items, int page, int size, long total) {
    int pages = (int) Math.ceil(total / (double) size);
    return new AuditEventPageResponse(items, page, size, total, pages, (long) page + 1 < pages);
  }
}
