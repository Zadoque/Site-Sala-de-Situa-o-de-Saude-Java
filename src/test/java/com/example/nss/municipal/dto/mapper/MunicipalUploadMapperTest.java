package com.example.nss.municipal.dto.mapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.nss.municipal.repository.MunicipalUploadRow;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import tools.jackson.databind.ObjectMapper;

class MunicipalUploadMapperTest {
  private static final MunicipalUploadMapper MAPPER =
      Mappers.getMapper(MunicipalUploadMapper.class);

  private final MunicipalUploadMapper mapper = MAPPER;
  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void omitsNullOptionalFieldsButKeepsPresentSupersedesId() {
    UUID supersedesId = UUID.randomUUID();
    var row =
        new MunicipalUploadRow(
            UUID.randomUUID(), "3301009", "DENG", "2026-03", "abc", "VALID", supersedesId, 1024);

    String json = objectMapper.writeValueAsString(mapper.toResponse(row));

    assertFalse(json.contains("reportUrl"));
    assertTrue(json.contains("\"supersedesUploadId\":\"" + supersedesId + "\""));
  }
}
