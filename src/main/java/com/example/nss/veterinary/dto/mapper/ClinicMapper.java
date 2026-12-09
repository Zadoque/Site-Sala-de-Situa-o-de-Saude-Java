package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.ClinicPageResponse;
import com.example.nss.veterinary.dto.response.ClinicResponse;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.entity.ClinicView;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface ClinicMapper {
  ClinicResponse toResponse(ClinicView view);

  default ClinicPageResponse toPageResponse(ClinicPage page) {
    int totalPages = (int) Math.ceil((double) page.totalElements() / page.size());
    return new ClinicPageResponse(
        page.items().stream().map(this::toResponse).toList(),
        page.page(),
        page.size(),
        page.totalElements(),
        totalPages,
        (long) page.page() + 1 < totalPages);
  }
}
