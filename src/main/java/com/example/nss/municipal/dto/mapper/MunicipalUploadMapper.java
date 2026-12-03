package com.example.nss.municipal.dto.mapper;

import com.example.nss.municipal.dto.response.MunicipalUploadResponse;
import com.example.nss.municipal.repository.MunicipalUploadRow;
import org.springframework.stereotype.Component;

@Component
public class MunicipalUploadMapper {
  public MunicipalUploadResponse toResponse(MunicipalUploadRow row) {
    return new MunicipalUploadResponse(
        row.id(),
        row.municipalityIbge(),
        row.disease(),
        row.competence(),
        row.sha256(),
        row.status(),
        row.supersedesUploadId(),
        row.effectiveLimitBytes(),
        null);
  }
}
