package com.example.nss.user.dto.mapper;

import com.example.nss.user.dto.response.AccessRequestPageResponse;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.entity.AccessRequestStatus;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface AccessRequestMapper {
  @Mapping(target = "requestedPermissions", expression = "java(status.requestedPermissions())")
  @Mapping(target = "approvedPermissions", expression = "java(status.approvedPermissions())")
  AccessRequestStatusResponse toStatusResponse(AccessRequestStatus status);

  default AccessRequestPageResponse toPageResponse(
      List<AccessRequestStatus> items, int page, int size, long totalElements) {
    int totalPages = (int) Math.ceil((double) totalElements / size);
    return new AccessRequestPageResponse(
        items.stream().map(this::toStatusResponse).toList(),
        page,
        size,
        totalElements,
        totalPages,
        (long) page + 1 < totalPages);
  }
}
