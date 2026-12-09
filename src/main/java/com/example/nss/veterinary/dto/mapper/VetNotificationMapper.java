package com.example.nss.veterinary.dto.mapper;

import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.repository.VetNotificationRow;
import java.util.Locale;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface VetNotificationMapper {
  @Mapping(target = "protocol", expression = "java(protocol(row))")
  @Mapping(target = "sourceDataset", constant = "VETERINARY_CLINICAL_V1")
  VetNotificationResponse toResponse(VetNotificationRow row);

  default String protocol(VetNotificationRow row) {
    return "VET-" + row.id().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
  }
}
