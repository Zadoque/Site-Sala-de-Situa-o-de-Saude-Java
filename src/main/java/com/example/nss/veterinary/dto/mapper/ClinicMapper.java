package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.ClinicPageResponse;
import com.example.nss.veterinary.dto.response.ClinicResponse;
import com.example.nss.veterinary.entity.ClinicPage;
import com.example.nss.veterinary.entity.ClinicView;
import org.springframework.stereotype.Component;

@Component
public class ClinicMapper {
  public ClinicResponse toResponse(ClinicView view) {
    return new ClinicResponse(
        view.id(),
        view.name(),
        view.municipalityIbge(),
        view.status(),
        view.address(),
        view.version());
  }

  public ClinicPageResponse toPageResponse(ClinicPage page) {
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
