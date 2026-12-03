package com.example.nss.user.dto.mapper;

import com.example.nss.user.dto.response.AccessRequestPageResponse;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.entity.AccessRequestStatus;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AccessRequestMapper {
  public AccessRequestStatusResponse toStatusResponse(AccessRequestStatus status) {
    return new AccessRequestStatusResponse(
        status.id(),
        status.status(),
        status.createdAt(),
        status.emailVerifiedAt(),
        status.applicantName(),
        status.email(),
        status.justification(),
        status.requestedPermissions(),
        status.approvedPermissions());
  }

  public AccessRequestPageResponse toPageResponse(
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
