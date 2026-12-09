package com.example.nss.municipal.dto.mapper;

import com.example.nss.municipal.dto.response.MunicipalUploadResponse;
import com.example.nss.municipal.repository.MunicipalUploadRow;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
@FunctionalInterface
public interface MunicipalUploadMapper {
  @Mapping(target = "reportUrl", ignore = true)
  MunicipalUploadResponse toResponse(MunicipalUploadRow row);
}
