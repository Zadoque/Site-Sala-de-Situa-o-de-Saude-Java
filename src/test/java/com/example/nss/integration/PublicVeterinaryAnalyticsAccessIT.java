package com.example.nss.integration;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.veterinary.repository.AnimalMetadataRepository;
import com.example.nss.veterinary.repository.AnimalMetadataSnapshot;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
    properties = {
      "nss.public.human-analytics-enabled=false",
      "nss.public.veterinary-analytics-enabled=true"
    })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicVeterinaryAnalyticsAccessIT {
  private static final String SOURCE = "ESPORO_HISTORICAL_GABRIEL";

  @Autowired MockMvc mockMvc;
  @MockitoBean AnimalMetadataRepository metadata;

  @Test
  void veterinaryFlagAllowsOnlyItsAnonymousAnalyticsMetadata() throws Exception {
    when(metadata.current(SOURCE))
        .thenReturn(
            Optional.of(
                new AnimalMetadataSnapshot(
                    SOURCE,
                    "public-fingerprint",
                    "MUNICIPALITY",
                    "NOTIFICATION_MUNICIPALITY",
                    1,
                    1,
                    0,
                    0,
                    List.of(),
                    List.of(2026),
                    OffsetDateTime.parse("2026-11-20T00:00:00Z"))));
    when(metadata.availableMonthsByYear(SOURCE)).thenReturn(Map.of("2026", List.of(1)));

    mockMvc
        .perform(get("/api/v1/animal/epidemiology/metadata").param("sourceDataset", SOURCE))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sourceDataset").value(SOURCE))
        .andExpect(jsonPath("$.publicationFingerprint").value("public-fingerprint"));
    mockMvc.perform(get("/api/v1/diseases")).andExpect(status().isForbidden());
    mockMvc
        .perform(get("/api/v1/animal/epidemiology/summary").param("sourceDataset", SOURCE))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/animal/notifications")).andExpect(status().isUnauthorized());
  }
}
