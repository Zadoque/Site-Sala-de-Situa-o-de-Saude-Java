package com.example.nss.integration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.nss.analytics.dto.request.EpidemiologyFilterRequest;
import com.example.nss.analytics.entity.Geography;
import com.example.nss.analytics.repository.DiseaseRow;
import com.example.nss.analytics.repository.EpidemiologyRepository;
import com.example.nss.analytics.repository.EpidemiologyTotals;
import com.example.nss.analytics.repository.MetadataCatalogRow;
import com.example.nss.analytics.repository.TerritoryAggregate;
import com.example.nss.analytics.service.EpidemiologyService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EpidemiologyControllerIntegrationIT {
  @Autowired MockMvc mockMvc;
  @Autowired EpidemiologyService service;

  @MockitoBean EpidemiologyRepository repository;
  @MockitoBean com.example.nss.analytics.security.HumanAnalyticsAuthorization grantScope;

  @Test
  void returnsMunicipalityAnalyticsThroughTheRealService() throws Exception {
    when(grantScope.isQueryAllowed(
            any(Authentication.class), any(Geography.class), any(EpidemiologyFilterRequest.class)))
        .thenReturn(true);
    when(repository.temporalScopePublished(any())).thenReturn(true);
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(8L, 5L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(List.of(new TerritoryAggregate("3301009", 5L)));

    mockMvc
        .perform(
            get("/api/v1/epidemiology/municipalities")
                .with(
                    user("analyst@nss.test")
                        .authorities(new SimpleGrantedAuthority("PERM_map.human.view")))
                .param("disease", "DENG")
                .param("year", "2026")
                .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalNotifications").value(8))
        .andExpect(jsonPath("$.coverage.status").value("PARTIAL"))
        .andExpect(jsonPath("$.coverage.unmappedNotificationsTotal").value(3));
  }

  @Test
  void returnsUnavailableForAnUnsupportedNeighborhoodDrilldown() throws Exception {
    when(grantScope.isQueryAllowed(
            any(Authentication.class),
            eq(Geography.NEIGHBORHOOD),
            any(EpidemiologyFilterRequest.class)))
        .thenReturn(true);
    var result =
        mockMvc
            .perform(
                get("/api/v1/epidemiology/neighborhoods")
                    .with(
                        user("analyst@nss.test")
                            .authorities(new SimpleGrantedAuthority("PERM_map.human.view")))
                    .param("municipalityCode", "3302403"))
            .andReturn();

    verify(grantScope)
        .isQueryAllowed(
            any(Authentication.class),
            eq(Geography.NEIGHBORHOOD),
            any(EpidemiologyFilterRequest.class));
    org.junit.jupiter.api.Assertions.assertEquals(200, result.getResponse().getStatus());
    org.junit.jupiter.api.Assertions.assertTrue(
        result.getResponse().getContentAsString().contains("\"totalNotifications\":null"));
    org.junit.jupiter.api.Assertions.assertTrue(
        result.getResponse().getContentAsString().contains("UNAVAILABLE"));

    verify(repository).publicationFingerprint();
    verifyNoMoreInteractions(repository);
  }

  @Test
  void exposesDiseasesAndMetadataThroughTheRealController() throws Exception {
    when(grantScope.canReadPublicMetadata(any())).thenReturn(true);
    when(repository.diseases()).thenReturn(List.of(new DiseaseRow("DENG", "Dengue")));
    when(repository.metadataCatalog())
        .thenReturn(List.of(new MetadataCatalogRow("DENG", 2026, List.of(1), false)));

    mockMvc
        .perform(
            get("/api/v1/diseases")
                .with(
                    user("analyst@nss.test")
                        .authorities(new SimpleGrantedAuthority("PERM_map.human.view"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0]").value("DENG"));
    mockMvc
        .perform(
            get("/api/v1/epidemiology/metadata")
                .with(
                    user("analyst@nss.test")
                        .authorities(new SimpleGrantedAuthority("PERM_map.human.view"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.availableYears[0]").value(2026));
    mockMvc
        .perform(
            get("/api/v1/epidemiology/metadata")
                .with(
                    user("analyst@nss.test")
                        .authorities(new SimpleGrantedAuthority("PERM_map.human.view"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.availableYears[0]").value(2026));
  }

  @Test
  void rejectsHumanMapWithoutRoleOrGrant() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/epidemiology/municipalities")
                .with(user("ordinary@nss.test").roles("USER")))
        .andExpect(status().isForbidden());
  }

  @Test
  void rejectsAnonymousHumanMapWhenPublicFlagIsDisabled() throws Exception {
    mockMvc.perform(get("/api/v1/diseases")).andExpect(status().isForbidden());
  }

  @Test
  void permitsAnonymousHumanMapWhenFeatureAuthorizationIsEnabled() throws Exception {
    when(grantScope.isPublicOrAllowed(any())).thenReturn(true);
    when(grantScope.canReadPublicMetadata(any())).thenReturn(true);
    when(repository.diseases()).thenReturn(List.of(new DiseaseRow("DENG", "Dengue")));

    mockMvc
        .perform(get("/api/v1/diseases"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0]").value("DENG"));
  }

  @Test
  void administratorRoleReceivesTheAutomaticHumanMapAuthority() throws Exception {
    when(grantScope.isQueryAllowed(
            any(Authentication.class), any(Geography.class), any(EpidemiologyFilterRequest.class)))
        .thenReturn(true);
    when(repository.temporalScopePublished(any())).thenReturn(true);
    when(repository.totals(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(new EpidemiologyTotals(2L, 2L));
    when(repository.aggregate(any(), eq(Geography.MUNICIPALITY), any()))
        .thenReturn(List.of(new TerritoryAggregate("3301009", 2L)));

    mockMvc
        .perform(
            get("/api/v1/epidemiology/municipalities")
                .with(user("admin@nss.test").roles("ADMINISTRADOR", "ESCRITOR"))
                .param("disease", "DENG")
                .param("year", "2026"))
        .andExpect(status().isOk());
  }

  @Test
  @WithMockUser(roles = "USER")
  void deniesDirectServiceInvocationBeforeRepositoryAccess() {
    org.junit.jupiter.api.Assertions.assertThrows(
        AccessDeniedException.class,
        () ->
            service.query(
                "MUNICIPALITY",
                new EpidemiologyFilterRequest(
                    "DENG", 2026, null, null, null, null, null, null, null)));
    verifyNoInteractions(repository);
  }

  @Test
  @WithMockUser(roles = "USER")
  void deniesExportServiceInvocationBeforeRepositoryAccess() {
    org.junit.jupiter.api.Assertions.assertThrows(
        AccessDeniedException.class,
        () ->
            service.export(
                "MUNICIPALITY",
                new EpidemiologyFilterRequest("DENG", 2026, 1, "F", "20_39", "3301009", null),
                "fingerprint"));

    verify(grantScope)
        .isAllowed(
            any(Authentication.class),
            eq(Geography.MUNICIPALITY),
            any(EpidemiologyFilterRequest.class));
    verifyNoInteractions(repository);
  }
}
