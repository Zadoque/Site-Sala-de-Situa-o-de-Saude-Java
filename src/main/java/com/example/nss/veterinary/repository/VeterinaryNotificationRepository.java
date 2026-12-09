package com.example.nss.veterinary.repository;

import com.example.nss.veterinary.dto.request.VetNotificationRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VeterinaryNotificationRepository {
  private final JdbcTemplate jdbc;

  public VeterinaryNotificationRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Long userId(String email) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email) = lower(?)", Long.class, email);
  }

  public boolean hasActiveClinic(UUID clinicId, long userId) {
    return !jdbc.queryForList(
            "SELECT m.id FROM veterinary.clinics c JOIN veterinary.clinic_memberships m"
                + " ON m.clinic_id = c.id AND m.status = 'ACTIVE' WHERE c.id = ? "
                + "AND c.status = 'ACTIVE' AND m.user_id = ? FOR SHARE OF c, m",
            Long.class,
            clinicId,
            userId)
        .isEmpty();
  }

  public ExistingVetNotification findBySourceEvent(UUID sourceEvent) {
    return jdbc
        .query(
            "SELECT id, clinic_id, status, created_at, version, species_code, sex_code, castration_code, age_band_code, breed_name, is_mixed_breed, notification_date, age_unknown_reason, territory_basis, notification_municipality_ibge, municipality_ibge, neighborhood_id, submitted_by FROM veterinary.notifications WHERE source_event_id = ?",
            (rs, row) ->
                new ExistingVetNotification(
                    new VetNotificationRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("clinic_id", UUID.class),
                        rs.getString("status"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getLong("version")),
                    rs.getObject("clinic_id", UUID.class),
                    rs.getInt("species_code"),
                    rs.getString("sex_code"),
                    rs.getInt("castration_code"),
                    rs.getInt("age_band_code"),
                    rs.getString("breed_name"),
                    (Boolean) rs.getObject("is_mixed_breed"),
                    rs.getObject("notification_date", java.time.LocalDate.class),
                    rs.getString("age_unknown_reason"),
                    rs.getString("territory_basis"),
                    rs.getString("notification_municipality_ibge"),
                    rs.getString("municipality_ibge"),
                    rs.getString("neighborhood_id"),
                    rs.getLong("submitted_by")),
            sourceEvent)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public void insertSubmission(
      UUID id,
      VetNotificationRequest input,
      long actor,
      int ageBand,
      String territory,
      UUID sourceEvent) {
    jdbc.update(
        "INSERT INTO veterinary.notifications(id, clinic_id, submitted_by, disease_code, species_code, sex_code, castration_code, age_band_code, breed_name, is_mixed_breed, notification_date, date_missing_reason, age_unknown_reason, territory_basis, notification_municipality_ibge, municipality_ibge, neighborhood_id, status, source_event_id) VALUES (?, ?, ?, 'ESPORO', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?)",
        id,
        input.clinicId(),
        actor,
        input.speciesCode(),
        input.sexCode(),
        input.castrationCode(),
        ageBand,
        input.breedName(),
        input.mixedBreed(),
        input.notificationDate(),
        input.notificationDate() == null ? "NOT_INFORMED" : null,
        ageReason(input),
        territory,
        input.notificationMunicipalityIbge(),
        input.residenceMunicipalityIbge(),
        input.residenceTerritoryCode(),
        sourceEvent);
  }

  public void insertSubmitEvent(UUID id, long actor) {
    jdbc.update(
        "INSERT INTO veterinary.notification_events(id, notification_id, event_type, actor_user_id, event_payload) VALUES (?, ?, 'SUBMIT', ?, '{}'::jsonb)",
        UUID.randomUUID(),
        id,
        actor);
  }

  public void enqueueReceipt(UUID id, String principal, UUID clinicId, String protocol) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id, event_key, template_key, recipient_email, payload, dedupe_key) VALUES (?, 'VET_NOTIFICATION_RECEIVED', 'VET_NOTIFICATION_RECEIPT', ?, ?::jsonb, ?)",
        UUID.randomUUID(),
        principal,
        "{\"values\":{\"protocol\":\""
            + protocol
            + "\",\"clinic\":\""
            + clinicId
            + "\",\"status\":\"SUBMITTED\"}}",
        "vet-notification-receipt:" + id);
  }

  public boolean isActiveMember(UUID clinicId, long actor) {
    return jdbc.queryForObject(
        "SELECT EXISTS (SELECT 1 FROM veterinary.clinics c JOIN veterinary.clinic_memberships m"
            + " ON m.clinic_id=c.id WHERE c.id=? AND c.status='ACTIVE' AND m.user_id=? AND m.status='ACTIVE')",
        Boolean.class,
        clinicId,
        actor);
  }

  public long count(UUID clinicId, long actor, boolean broadScope) {
    return broadScope
        ? jdbc.queryForObject(
            "SELECT count(*) FROM veterinary.notifications WHERE clinic_id = ?",
            Long.class,
            clinicId)
        : jdbc.queryForObject(
            "SELECT count(*) FROM veterinary.notifications n WHERE n.clinic_id = ? AND EXISTS (SELECT 1 FROM veterinary.clinic_memberships m JOIN veterinary.clinics c ON c.id=m.clinic_id AND c.status='ACTIVE' WHERE m.clinic_id = n.clinic_id AND m.user_id = ? AND m.status = 'ACTIVE')",
            Long.class,
            clinicId,
            actor);
  }

  public List<VetNotificationRow> page(
      UUID clinicId, long actor, boolean broadScope, int size, long offset) {
    return broadScope
        ? jdbc.query(
            "SELECT id, clinic_id, status, created_at, version FROM veterinary.notifications WHERE clinic_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
            this::map,
            clinicId,
            size,
            offset)
        : jdbc.query(
            "SELECT n.id, n.clinic_id, n.status, n.created_at, n.version FROM veterinary.notifications n WHERE n.clinic_id = ? AND EXISTS (SELECT 1 FROM veterinary.clinic_memberships m JOIN veterinary.clinics c ON c.id=m.clinic_id AND c.status='ACTIVE' WHERE m.clinic_id = n.clinic_id AND m.user_id = ? AND m.status = 'ACTIVE') ORDER BY n.created_at DESC, n.id DESC LIMIT ? OFFSET ?",
            this::map,
            clinicId,
            actor,
            size,
            offset);
  }

  public UUID completedCorrection(long actor, String route, UUID key) {
    return jdbc
        .query(
            "SELECT resource_ref FROM operational.idempotency_records WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='COMPLETED'",
            (rs, row) -> rs.getString(1),
            Long.toString(actor),
            route,
            key)
        .stream()
        .findFirst()
        .map(UUID::fromString)
        .orElse(null);
  }

  public boolean claimCorrection(long actor, String route, UUID key, String fingerprint) {
    return jdbc.update(
            "INSERT INTO operational.idempotency_records(principal_key,route_key,idempotency_key,request_sha256,status,expires_at) VALUES (?,?,?,?, 'PROCESSING',now()+interval '24 hours') ON CONFLICT DO NOTHING",
            Long.toString(actor),
            route,
            key,
            fingerprint)
        == 1;
  }

  public UUID lockNotificationClinic(UUID notificationId) {
    return jdbc.queryForObject(
        "SELECT clinic_id FROM veterinary.notifications WHERE id = ? FOR UPDATE",
        (rs, row) -> rs.getObject("clinic_id", UUID.class),
        notificationId);
  }

  public String completedReviewFingerprint(long actor, String route, UUID key) {
    return jdbc
        .query(
            "SELECT request_sha256 FROM operational.idempotency_records "
                + "WHERE principal_key=? AND route_key=? AND idempotency_key=? AND status='COMPLETED'",
            (rs, row) -> rs.getString(1),
            Long.toString(actor),
            route,
            key)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public int decide(UUID id, long version, long actor, String decision) {
    return jdbc.update(
        "UPDATE veterinary.notifications SET status=?, version=version+1, "
            + "validated_by=CASE WHEN ?='VALIDATED' THEN ? ELSE NULL END, "
            + "validated_at=CASE WHEN ?='VALIDATED' THEN now() ELSE NULL END "
            + "WHERE id=? AND version=? AND status IN ('SUBMITTED','UNDER_REVIEW')",
        decision,
        decision,
        actor,
        decision,
        id,
        version);
  }

  public void enqueueReview(UUID id, String protocol, String status) {
    jdbc.update(
        "INSERT INTO messaging.outbox(id,event_key,template_key,recipient_email,payload,dedupe_key) "
            + "SELECT ?, 'VET_NOTIFICATION_REVIEWED', 'VET_NOTIFICATION_REVIEW', u.email, "
            + "jsonb_build_object('values',jsonb_build_object('protocol',CAST(? AS text),'status',CAST(? AS text))), "
            + "? FROM veterinary.notifications n JOIN public.users u ON u.id=n.submitted_by WHERE n.id=?",
        UUID.randomUUID(),
        protocol,
        status,
        "vet-notification-review:" + id,
        id);
  }

  private String ageReason(VetNotificationRequest input) {
    return input.ageUnknownReason() == null ? null : input.ageUnknownReason().trim();
  }

  public int cancel(UUID notificationId) {
    return jdbc.update(
        "UPDATE veterinary.notifications SET status = 'CANCELLED', version = version + 1 WHERE id = ? AND status NOT IN ('CANCELLED', 'SUPERSEDED')",
        notificationId);
  }

  public void insertCorrectionEvent(UUID notificationId, long actor, String kind, String reason) {
    jdbc.update(
        "INSERT INTO veterinary.notification_events(id, notification_id, event_type, actor_user_id, reason) VALUES (?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        notificationId,
        kind,
        actor,
        reason);
  }

  public void insertRectification(
      UUID id,
      UUID clinicId,
      long actor,
      UUID supersedesId,
      VetNotificationRequest input,
      int ageBand,
      String territory) {
    jdbc.update(
        "INSERT INTO veterinary.notifications(id, clinic_id, submitted_by, supersedes_notification_id, disease_code, species_code, sex_code, castration_code, age_band_code, breed_name, is_mixed_breed, notification_date, date_missing_reason, age_unknown_reason, territory_basis, notification_municipality_ibge, municipality_ibge, neighborhood_id, status, source_event_id) VALUES (?, ?, ?, ?, 'ESPORO', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?)",
        id,
        clinicId,
        actor,
        supersedesId,
        input.speciesCode(),
        input.sexCode(),
        input.castrationCode(),
        ageBand,
        input.breedName(),
        input.mixedBreed(),
        input.notificationDate(),
        input.notificationDate() == null ? "NOT_INFORMED" : null,
        ageReason(input),
        territory,
        input.notificationMunicipalityIbge(),
        input.residenceMunicipalityIbge(),
        input.residenceTerritoryCode(),
        UUID.randomUUID());
  }

  public int supersede(UUID notificationId) {
    return jdbc.update(
        "UPDATE veterinary.notifications SET status = 'SUPERSEDED', version = version + 1 WHERE id = ? AND status NOT IN ('CANCELLED', 'SUPERSEDED')",
        notificationId);
  }

  public void completeCorrection(long actor, String route, UUID key, UUID resource) {
    jdbc.update(
        "UPDATE operational.idempotency_records SET status='COMPLETED', http_status=200, resource_ref=?, completed_at=now() WHERE principal_key=? AND route_key=? AND idempotency_key=?",
        resource.toString(),
        Long.toString(actor),
        route,
        key);
  }

  public VetNotificationRow find(UUID id) {
    return jdbc.queryForObject(
        "SELECT id, clinic_id, status, created_at, version FROM veterinary.notifications WHERE id = ?",
        this::map,
        id);
  }

  @SuppressWarnings("PMD.UnusedFormalParameter")
  private VetNotificationRow map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new VetNotificationRow(
        rs.getObject("id", UUID.class),
        rs.getObject("clinic_id", UUID.class),
        rs.getString("status"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getLong("version"));
  }
}
