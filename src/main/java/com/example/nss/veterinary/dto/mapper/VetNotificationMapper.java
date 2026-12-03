package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.repository.VetNotificationRow;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class VetNotificationMapper {
  public VetNotificationResponse toResponse(VetNotificationRow row) {
    String protocol =
        "VET-" + row.id().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    return new VetNotificationResponse(
        row.id(),
        row.clinicId(),
        row.status(),
        protocol,
        row.createdAt(),
        row.dataVersion(),
        "VETERINARY_CLINICAL_V1");
  }
}
