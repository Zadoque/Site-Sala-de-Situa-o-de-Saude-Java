package com.example.nss.analytics.dto.response;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MetadataResponseTest {
  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  void keepsDefaultValuesAndSerializesMunicipalityOnlyScopesWithTheSameJsonShape()
      throws Exception {
    var response =
        new MetadataResponse(
            List.of(2026),
            Map.of("2026", List.of(1)),
            Map.of("SIFA", Map.of("2026", List.of(1))),
            List.of("MUNICIPALITY"),
            List.of("20_39"),
            List.of("ALL"),
            List.of(new MunicipalityOnlyScopeResponse("SIFA", 2026)),
            "UNAVAILABLE");

    assertEquals("UNAVAILABLE", response.publicationFingerprint());
    var json = objectMapper.readTree(objectMapper.writeValueAsBytes(response));
    assertEquals("SIFA", json.at("/municipalityOnlyScopes/0/disease").asText());
    assertEquals(2026, json.at("/municipalityOnlyScopes/0/year").asInt());
    assertEquals(1, json.at("/availableMonthsByDiseaseAndYear/SIFA/2026/0").asInt());
    assertEquals("UNAVAILABLE", json.get("publicationFingerprint").asText());
  }
}
