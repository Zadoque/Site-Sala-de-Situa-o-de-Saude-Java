package com.example.nss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.nss.audit.dto.mapper.AuditMapper;
import com.example.nss.audit.dto.response.AuditEventResponse;
import com.example.nss.audit.repository.AuditEventRow;
import com.example.nss.bulletin.dto.mapper.PublicBulletinMapper;
import com.example.nss.bulletin.dto.response.PublicBulletinResponse;
import com.example.nss.bulletin.repository.PublicBulletinRow;
import com.example.nss.cms.dto.mapper.AssetMapper;
import com.example.nss.cms.dto.response.AssetResponse;
import com.example.nss.institutional.dto.mapper.InstitutionalMapper;
import com.example.nss.institutional.dto.mapper.TeamMapper;
import com.example.nss.institutional.dto.request.TeamMemberRequest;
import com.example.nss.institutional.dto.response.BrandAssetResponse;
import com.example.nss.institutional.dto.response.LegalPublishedResponse;
import com.example.nss.institutional.dto.response.LegalResponse;
import com.example.nss.institutional.dto.response.TeamMemberResponse;
import com.example.nss.institutional.repository.BrandAssetRow;
import com.example.nss.institutional.repository.LegalRevisionRow;
import com.example.nss.municipal.dto.mapper.MunicipalUploadMapper;
import com.example.nss.municipal.dto.response.MunicipalUploadResponse;
import com.example.nss.municipal.repository.MunicipalUploadRow;
import com.example.nss.user.dto.mapper.AccessRequestMapper;
import com.example.nss.user.dto.response.AccessRequestStatusResponse;
import com.example.nss.user.entity.AccessRequestStatus;
import com.example.nss.veterinary.dto.mapper.ClinicMapper;
import com.example.nss.veterinary.dto.mapper.PostalCodeMapper;
import com.example.nss.veterinary.dto.mapper.VetNotificationMapper;
import com.example.nss.veterinary.dto.response.ClinicResponse;
import com.example.nss.veterinary.dto.response.PostalCodeResponse;
import com.example.nss.veterinary.dto.response.VetNotificationResponse;
import com.example.nss.veterinary.entity.ClinicView;
import com.example.nss.veterinary.repository.VetNotificationRow;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class StructuralMapperTest {
  private static final UUID ID = UUID.fromString("12345678-9abc-4def-8123-456789abcdef");
  private static final Instant TIME = Instant.parse("2026-01-01T00:00:00Z");
  private static final OffsetDateTime DATE = OffsetDateTime.parse("2026-01-01T00:00:00Z");

  @Test
  void mapsAuditProjectionAndRenamedFields() {
    var mapper = Mappers.getMapper(AuditMapper.class);
    var row = new AuditEventRow(3L, "LOGIN", "OK", "USER", "42", DATE);
    assertEquals(
        new AuditEventResponse(3L, "LOGIN", "OK", "USER", "42", DATE), mapper.toResponse(row));
    assertNull(mapper.toResponse(null));
  }

  @Test
  void mapsPublicBulletinAndDisclaimer() {
    var mapper = Mappers.getMapper(PublicBulletinMapper.class);
    var row =
        new PublicBulletinRow(
            ID, "ESPORO", "2026-01", "3301009", "PUBLISHED", "fp", "GOLD", DATE, 2L);
    assertEquals(
        new PublicBulletinResponse(
            ID,
            "ESPORO",
            "2026-01",
            "3301009",
            "PUBLISHED",
            "fp",
            "GOLD",
            DATE,
            2L,
            "Notificações não equivalem a casos confirmados."),
        mapper.toResponse(row));
    assertNull(mapper.toResponse(null));
  }

  @Test
  void mapsAssetScalars() {
    var mapper = Mappers.getMapper(AssetMapper.class);
    assertEquals(
        new AssetResponse(ID, "sha", "image/png", 12L, 2, 3),
        mapper.toResponse(ID, "sha", "image/png", 12L, 2, 3));
    assertEquals(
        new AssetResponse(null, null, null, 0L, 0, 0),
        mapper.toResponse(null, null, null, 0L, 0, 0));
  }

  @Test
  void mapsLegalRevisionAndBrandAsset() {
    var mapper = Mappers.getMapper(InstitutionalMapper.class);
    var legal = new LegalResponse("privacy", "<p>text</p>", 2, DATE);
    assertEquals(legal, mapper.toLegal("privacy", "<p>text</p>", 2, DATE));
    assertEquals(legal, mapper.toLegal(new LegalRevisionRow("privacy", "<p>text</p>", 2, DATE)));
    assertEquals(new LegalResponse(null, null, 0, null), mapper.toLegal(null, null, 0, null));
    assertNull(mapper.toLegal((LegalRevisionRow) null));
    assertEquals(new LegalPublishedResponse(true, 2), mapper.toPublished(2));

    var asset = new BrandAssetResponse(ID, "UENF", "https://example.org", "rights", 2);
    assertEquals(asset, mapper.toBrandAsset(ID, "UENF", "https://example.org", "rights", 2));
    assertEquals(
        asset,
        mapper.toBrandAsset(new BrandAssetRow(ID, "UENF", "https://example.org", "rights", 2)));
    assertEquals(
        new BrandAssetResponse(null, null, null, null, 0),
        mapper.toBrandAsset(null, null, null, null, 0));
    assertNull(mapper.toBrandAsset((BrandAssetRow) null));
    assertEquals(List.of(asset), mapper.toBrand(List.of(asset)).assets());
  }

  @Test
  void mapsTeamMemberWithImmutableSocialLinks() {
    var mapper = Mappers.getMapper(TeamMapper.class);
    var links = new ArrayList<>(List.of("https://example.org"));
    var member = new TeamMemberRequest("1", "Name", "Role", "Description", ID, links, true);
    var response = mapper.toResponse(member);
    assertEquals(
        new TeamMemberResponse(
            "1", "Name", "Role", "Description", ID, List.of("https://example.org"), true),
        response);
    links.clear();
    assertEquals(List.of("https://example.org"), response.socialLinks());
    assertThrows(UnsupportedOperationException.class, () -> response.socialLinks().clear());
    assertEquals(
        List.of(),
        mapper
            .toResponse(new TeamMemberRequest("2", "Name", "Role", null, null, null, false))
            .socialLinks());
    assertNull(mapper.toResponse(null));
  }

  @Test
  void mapsMunicipalUploadWithoutReportUrl() {
    var mapper = Mappers.getMapper(MunicipalUploadMapper.class);
    var row = new MunicipalUploadRow(ID, "3301009", "DENGUE", "2026-01", "sha", "READY", null, 42L);
    assertEquals(
        new MunicipalUploadResponse(
            ID, "3301009", "DENGUE", "2026-01", "sha", "READY", null, 42L, null),
        mapper.toResponse(row));
    assertNull(mapper.toResponse(null));
  }

  @Test
  void mapsAccessRequestPermissions() {
    var mapper = Mappers.getMapper(AccessRequestMapper.class);
    var row =
        new AccessRequestStatus(
            ID,
            "PENDING",
            TIME,
            null,
            "Name",
            "user@example.org",
            "Reason",
            List.of("map.human.view"),
            List.of());
    assertEquals(
        new AccessRequestStatusResponse(
            ID,
            "PENDING",
            TIME,
            null,
            "Name",
            "user@example.org",
            "Reason",
            List.of("map.human.view"),
            List.of()),
        mapper.toStatusResponse(row));
    assertNull(mapper.toStatusResponse(null));
  }

  @Test
  void mapsClinicProjection() {
    var mapper = Mappers.getMapper(ClinicMapper.class);
    assertEquals(
        new ClinicResponse(ID, "Clinic", "3301009", "ACTIVE", "Address", 2),
        mapper.toResponse(new ClinicView(ID, "Clinic", "3301009", "ACTIVE", "Address", 2)));
    assertNull(mapper.toResponse(null));
  }

  @Test
  void mapsPostalCodeAndEmptyFields() {
    var mapper = Mappers.getMapper(PostalCodeMapper.class);
    assertEquals(
        new PostalCodeResponse("28000000", "Street", "District", "Campos", "RJ", "LOCAL"),
        mapper.toResponse("28000000", "Street", "District", "Campos", "RJ", "LOCAL"));
    assertEquals(
        new PostalCodeResponse(null, null, null, null, null, null),
        mapper.toResponse(null, null, null, null, null, null));
  }

  @Test
  void mapsVeterinaryProtocolAndSource() {
    var mapper = Mappers.getMapper(VetNotificationMapper.class);
    assertEquals(
        new VetNotificationResponse(
            ID, ID, "READY", "VET-123456789ABC", TIME, 2L, "VETERINARY_CLINICAL_V1"),
        mapper.toResponse(new VetNotificationRow(ID, ID, "READY", TIME, 2L)));
    assertNull(mapper.toResponse(null));
  }
}
