package com.example.nss.veterinary.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AnimalEpidemiologyServiceTest {
  @Test
  void historicalSummaryIsMunicipalOnlyAndDoesNotQueryLiveVetData() {
    var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var response = new AnimalEpidemiologyService(jdbc).summary("ESPORO_HISTORICAL_GABRIEL", null, null);

    assertEquals("MUNICIPALITY_OF_NOTIFICATION", response.geographicBasis());
    assertEquals("UNAVAILABLE", response.coverage().status());
    assertEquals(0, response.items().size());
    verifyNoInteractions(jdbc);
  }

  @Test
  void historicalNeighborhoodsRemainUnavailableWithoutInventingTerritory() {
    var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var response = new AnimalEpidemiologyService(jdbc).neighborhoods("ESPORO_HISTORICAL_GABRIEL", "2024-01");

    assertEquals("MUNICIPALITY_ONLY", response.geographicBasis());
    assertEquals("UNAVAILABLE", response.coverage().status());
    assertEquals(0, response.items().size());
    verifyNoInteractions(jdbc);
  }

  @Test
  void historicalExportIsRejectedInsteadOfProducingAnUntraceableFile() {
    var jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);

    var error = assertThrows(ResponseStatusException.class,
        () -> new AnimalEpidemiologyService(jdbc).export("ESPORO_HISTORICAL_GABRIEL", null));

    assertEquals(422, error.getStatusCode().value());
    verifyNoInteractions(jdbc);
  }
}
