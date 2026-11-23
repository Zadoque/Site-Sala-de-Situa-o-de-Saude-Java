package com.example.nss.veterinary.service;

import com.example.nss.veterinary.dto.VetNotificationInput;
import com.example.nss.veterinary.dto.VetNotificationResponse;
import com.example.nss.veterinary.dto.VetCorrectionInput;
import java.util.UUID;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VeterinaryNotificationService {
  private final JdbcTemplate jdbc;

  @Transactional
  public VetNotificationResponse submit(VetNotificationInput input, String principal, String idempotencyKey) {
    UUID sourceEvent = UUID.fromString(idempotencyKey);
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    int eligible = jdbc.queryForObject("SELECT count(*) FROM veterinary.clinics c JOIN veterinary.clinic_memberships m ON m.clinic_id = c.id AND m.status = 'ACTIVE' WHERE c.id = ? AND c.status = 'ACTIVE' AND m.user_id = ?", Integer.class, input.clinicId(), actor);
    if (eligible != 1) throw new org.springframework.security.access.AccessDeniedException("Vínculo clínico ativo necessário");
    var existing = jdbc.query("SELECT id, clinic_id, status, created_at, version, species_code, sex_code, castration_code, age_band_code, breed_name, is_mixed_breed, notification_date, territory_basis, municipality_ibge, neighborhood_id FROM veterinary.notifications WHERE source_event_id = ?", (rs, row) -> new ExistingNotification(
        new VetNotificationResponse(rs.getObject("id", UUID.class), rs.getObject("clinic_id", UUID.class), rs.getString("status"), "VET-" + rs.getObject("id", UUID.class).toString().replace("-", "").substring(0, 12).toUpperCase(), rs.getTimestamp("created_at").toInstant(), rs.getLong("version"), "VETERINARY_CLINICAL_V1"),
        rs.getObject("clinic_id", UUID.class), rs.getInt("species_code"), rs.getString("sex_code"), rs.getInt("castration_code"), rs.getInt("age_band_code"), rs.getString("breed_name"), (Boolean) rs.getObject("is_mixed_breed"), rs.getObject("notification_date", java.time.LocalDate.class), rs.getString("territory_basis"), rs.getString("municipality_ibge"), rs.getString("neighborhood_id")), sourceEvent);
    if (!existing.isEmpty()) {
      ExistingNotification value = existing.getFirst();
      if (!matches(value, input)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Idempotency-Key reutilizado com conteúdo diferente");
      return value.response();
    }
    UUID id = UUID.randomUUID();
    String territory = input.residenceMunicipalityIbge() == null ? "UNKNOWN_TERRITORY" : "ANIMAL_RESIDENCE_VERIFIED";
    int ageBand = ageBand(input.ageValue(), input.ageUnit());
    jdbc.update("INSERT INTO veterinary.notifications(id, clinic_id, submitted_by, disease_code, species_code, sex_code, castration_code, age_band_code, breed_name, is_mixed_breed, notification_date, date_missing_reason, territory_basis, municipality_ibge, neighborhood_id, status, source_event_id) VALUES (?, ?, ?, 'ESPORO', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?)", id, input.clinicId(), actor, input.speciesCode(), input.sexCode(), input.castrationCode(), ageBand, input.breedName(), input.mixedBreed(), input.notificationDate(), input.notificationDate() == null ? input.ageUnknownReason() == null ? "NOT_INFORMED" : input.ageUnknownReason() : null, territory, input.residenceMunicipalityIbge(), input.residenceTerritoryCode(), sourceEvent);
    jdbc.update("INSERT INTO veterinary.notification_events(id, notification_id, event_type, actor_user_id, event_payload) VALUES (?, ?, 'SUBMIT', ?, '{}'::jsonb)", UUID.randomUUID(), id, actor);
    jdbc.update("INSERT INTO messaging.outbox(id, event_key, template_key, recipient_email, payload, dedupe_key) VALUES (?, 'VET_NOTIFICATION_RECEIVED', 'VET_NOTIFICATION_RECEIPT', ?, ?::jsonb, ?)",
        UUID.randomUUID(), principal,
        "{\"values\":{\"protocol\":\"VET-" + id.toString().replace("-", "").substring(0, 12).toUpperCase() + "\",\"clinic\":\"" + input.clinicId() + "\",\"status\":\"SUBMITTED\"}}",
        "vet-notification-receipt:" + id);
    return new VetNotificationResponse(id, input.clinicId(), "SUBMITTED", "VET-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(), java.time.Instant.now(), 0, "VETERINARY_CLINICAL_V1");
  }

  @Transactional(readOnly = true)
  public VetNotificationPage page(UUID clinicId, int page, int size, String principal, boolean broadScope) {
    if (page < 0 || size < 1 || size > 60) throw new IllegalArgumentException("page/size inválidos");
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    if (!broadScope && !jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM veterinary.clinic_memberships WHERE clinic_id=? AND user_id=? AND status='ACTIVE')", Boolean.class, clinicId, actor)) {
      throw new org.springframework.security.access.AccessDeniedException("Vínculo clínico ativo necessário");
    }
    String scope = broadScope ? "" : " AND EXISTS (SELECT 1 FROM veterinary.clinic_memberships m WHERE m.clinic_id = n.clinic_id AND m.user_id = ? AND m.status = 'ACTIVE')";
    long total = broadScope ? jdbc.queryForObject("SELECT count(*) FROM veterinary.notifications WHERE clinic_id = ?", Long.class, clinicId) : jdbc.queryForObject("SELECT count(*) FROM veterinary.notifications n WHERE n.clinic_id = ?" + scope, Long.class, clinicId, actor);
    List<VetNotificationResponse> items = broadScope ? jdbc.query("SELECT id, clinic_id, status, created_at, version FROM veterinary.notifications WHERE clinic_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?", this::map, clinicId, size, page * size) : jdbc.query("SELECT n.id, n.clinic_id, n.status, n.created_at, n.version FROM veterinary.notifications n WHERE n.clinic_id = ?" + scope + " ORDER BY n.created_at DESC LIMIT ? OFFSET ?", this::map, clinicId, actor, size, page * size);
    return new VetNotificationPage(items, page, size, total);
  }

  @Transactional
  public VetNotificationResponse correct(UUID notificationId, VetCorrectionInput input, String principal, String idempotencyKey) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, principal);
    UUID key;
    try { key = UUID.fromString(idempotencyKey); }
    catch (RuntimeException e) { throw new IllegalArgumentException("Idempotency-Key deve ser UUID"); }
    String route = "notification:correct:" + notificationId;
    List<String> completed = jdbc.queryForList("SELECT resource_ref FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='COMPLETED'", String.class, Long.toString(actor), route, key);
    if (!completed.isEmpty() && completed.getFirst() != null) return jdbc.queryForObject("SELECT id, clinic_id, status, created_at, version FROM veterinary.notifications WHERE id = ?", this::map, UUID.fromString(completed.getFirst()));
    if (jdbc.update("INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?,?,?,?, 'PROCESSING',now()+interval '24 hours') ON CONFLICT DO NOTHING", Long.toString(actor), route, key, sha256(input.kind() + "\u0000" + input.reason() + "\u0000" + notificationId)) != 1) throw new IllegalArgumentException("Idempotency-Key já utilizado");
    var original = jdbc.queryForObject("SELECT clinic_id FROM veterinary.notifications WHERE id = ? FOR UPDATE", (rs, row) -> rs.getObject("clinic_id", UUID.class), notificationId);
    int eligible = jdbc.queryForObject("SELECT count(*) FROM veterinary.clinic_memberships WHERE clinic_id = ? AND user_id = ? AND status = 'ACTIVE'", Integer.class, original, actor);
    if (eligible != 1) throw new org.springframework.security.access.AccessDeniedException("Vínculo clínico ativo necessário");
    if ("CANCELLATION".equals(input.kind())) {
      jdbc.update("UPDATE veterinary.notifications SET status = 'CANCELLED', version = version + 1 WHERE id = ? AND status NOT IN ('CANCELLED', 'SUPERSEDED')", notificationId);
      jdbc.update("INSERT INTO veterinary.notification_events(id, notification_id, event_type, actor_user_id, reason) VALUES (?, ?, 'CANCEL', ?, ?)", UUID.randomUUID(), notificationId, actor, input.reason());
      complete(actor, route, key, notificationId);
      return jdbc.queryForObject("SELECT id, clinic_id, status, created_at, version FROM veterinary.notifications WHERE id = ?", this::map, notificationId);
    }
    if (!"RECTIFICATION".equals(input.kind()) || input.correctedData() == null) throw new IllegalArgumentException("Retificação exige correctedData");
    VetNotificationInput corrected = input.correctedData();
    UUID id = UUID.randomUUID();
    String territory = corrected.residenceMunicipalityIbge() == null ? "UNKNOWN_TERRITORY" : "ANIMAL_RESIDENCE_VERIFIED";
    jdbc.update("INSERT INTO veterinary.notifications(id, clinic_id, submitted_by, supersedes_notification_id, disease_code, species_code, sex_code, castration_code, age_band_code, breed_name, is_mixed_breed, notification_date, date_missing_reason, territory_basis, municipality_ibge, neighborhood_id, status, source_event_id) VALUES (?, ?, ?, ?, 'ESPORO', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?)", id, original, actor, notificationId, corrected.speciesCode(), corrected.sexCode(), corrected.castrationCode(), ageBand(corrected.ageValue(), corrected.ageUnit()), corrected.breedName(), corrected.mixedBreed(), corrected.notificationDate(), corrected.notificationDate() == null ? "NOT_INFORMED" : null, territory, corrected.residenceMunicipalityIbge(), corrected.residenceTerritoryCode(), UUID.randomUUID());
    jdbc.update("UPDATE veterinary.notifications SET status = 'SUPERSEDED', version = version + 1 WHERE id = ? AND status NOT IN ('CANCELLED', 'SUPERSEDED')", notificationId);
    jdbc.update("INSERT INTO veterinary.notification_events(id, notification_id, event_type, actor_user_id, reason) VALUES (?, ?, 'RECTIFY', ?, ?)", UUID.randomUUID(), id, actor, input.reason());
    complete(actor, route, key, id);
    return jdbc.queryForObject("SELECT id, clinic_id, status, created_at, version FROM veterinary.notifications WHERE id = ?", this::map, id);
  }

  private void complete(long actor, String route, UUID key, UUID resource) {
    jdbc.update("UPDATE operational.idempotency_records SET status='COMPLETED', http_status=200, resource_ref=?, completed_at=now() WHERE principal_key=? AND route_key=? AND idempotency_key=?", resource.toString(), Long.toString(actor), route, key);
  }

  private String sha256(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (Exception e) { throw new IllegalStateException("SHA-256 indisponível", e); }
  }

  private VetNotificationResponse map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    UUID id = rs.getObject("id", UUID.class);
    return new VetNotificationResponse(id, rs.getObject("clinic_id", UUID.class), rs.getString("status"), "VET-" + id.toString().replace("-", "").substring(0, 12).toUpperCase(), rs.getTimestamp("created_at").toInstant(), rs.getLong("version"), "VETERINARY_CLINICAL_V1");
  }

  public record VetNotificationPage(List<VetNotificationResponse> items, int page, int size, long totalElements) {}

  private int ageBand(java.math.BigDecimal value, String unit) {
    if (value == null || "UNKNOWN".equals(unit)) return 0;
    java.math.BigDecimal years = "MONTHS".equals(unit) ? value.divide(java.math.BigDecimal.valueOf(12), java.math.MathContext.DECIMAL64) : value;
    if (years.compareTo(java.math.BigDecimal.ONE) < 0) return 1;
    if (years.compareTo(java.math.BigDecimal.valueOf(3)) < 0) return 2;
    if (years.compareTo(java.math.BigDecimal.valueOf(7)) < 0) return 3;
    if (years.compareTo(java.math.BigDecimal.valueOf(10)) < 0) return 4;
    return 5;
  }

  private boolean matches(ExistingNotification existing, VetNotificationInput input) {
    return Objects.equals(existing.clinicId(), input.clinicId())
        && existing.speciesCode() == input.speciesCode()
        && Objects.equals(existing.sexCode(), input.sexCode())
        && existing.castrationCode() == input.castrationCode()
        && existing.ageBandCode() == ageBand(input.ageValue(), input.ageUnit())
        && Objects.equals(existing.breedName(), input.breedName())
        && Objects.equals(existing.mixedBreed(), input.mixedBreed())
        && Objects.equals(existing.notificationDate(), input.notificationDate())
        && Objects.equals(existing.territoryBasis(), input.residenceMunicipalityIbge() == null ? "UNKNOWN_TERRITORY" : "ANIMAL_RESIDENCE_VERIFIED")
        && Objects.equals(existing.municipalityIbge(), input.residenceMunicipalityIbge())
        && Objects.equals(existing.neighborhoodId(), input.residenceTerritoryCode());
  }

  private record ExistingNotification(VetNotificationResponse response, UUID clinicId, int speciesCode,
      String sexCode, int castrationCode, int ageBandCode, String breedName, Boolean mixedBreed,
      java.time.LocalDate notificationDate, String territoryBasis, String municipalityIbge, String neighborhoodId) {}
}
