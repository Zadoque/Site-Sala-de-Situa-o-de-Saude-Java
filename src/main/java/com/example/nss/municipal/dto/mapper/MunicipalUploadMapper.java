package com.example.nss.municipal.dto.mapper;

import com.example.nss.municipal.dto.response.MunicipalUploadResponse;
import com.example.nss.municipal.repository.MunicipalUploadRow;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface MunicipalUploadMapper {
  @Mapping(target = "reportUrl", ignore = true)
  MunicipalUploadResponse toResponse(MunicipalUploadRow row);
}
