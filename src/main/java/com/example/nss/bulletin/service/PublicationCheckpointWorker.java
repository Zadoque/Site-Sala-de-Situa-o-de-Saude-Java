package com.example.nss.bulletin.service;

import com.example.nss.bulletin.entity.BulletinAutoScope;
import com.example.nss.bulletin.entity.BulletinPublication;
import com.example.nss.bulletin.entity.BulletinPublicationTotals;
import com.example.nss.bulletin.repository.BulletinCheckpointRepository;
import com.fasterxml.jackson.core.io.JsonStringEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PublicationCheckpointWorker {
  private final BulletinCheckpointRepository repository;

  @Value("${nss.bulletins.worker-enabled:false}")
  private boolean enabled;

  @Value("${nss.bulletins.review-recipient:}")
  private String reviewRecipient;

  @Scheduled(fixedDelayString = "${nss.bulletins.poll-ms:60000}")
  @Transactional
  public void poll() {
    if (!enabled) return;
    for (BulletinPublication publication : repository.publications()) {
      repository.observe(publication);
      generateEnabled(publication);
    }
  }

  private void generateEnabled(BulletinPublication publication) {
    for (BulletinAutoScope scope : repository.enabledScopes(publication.disease())) {
      BulletinPublicationTotals totals = repository.totals(publication, scope);
      if (totals == null || totals.publishedAt() == null) continue;
      String competence =
          publication.year() + "-" + String.format("%02d", totals.publishedAt().getMonthValue());
      String snapshot = snapshot(publication, scope, totals, competence);
      String fingerprint = sha256(snapshot);
      UUID issueId = UUID.randomUUID();
      repository.createIssue(issueId, publication, scope, competence);
      UUID issue = repository.lockIssue(publication, scope, competence);
      repository.supersedePending(issue, fingerprint);
      if (repository.revisionExists(issue, fingerprint)) continue;
      int revisionNumber = repository.nextRevisionNumber(issue);
      UUID revision = UUID.randomUUID();
      int inserted =
          repository.insertRevision(revision, issue, revisionNumber, fingerprint, snapshot);
      if (inserted == 1) enqueueReviewNotification(revision, publication, competence, fingerprint);
      repository.markGenerated(publication);
    }
  }

  private String snapshot(
      BulletinPublication publication,
      BulletinAutoScope scope,
      BulletinPublicationTotals totals,
      String competence) {
    return "{\"disease\":\""
        + jsonValue(publication.disease())
        + "\",\"competence\":\""
        + jsonValue(competence)
        + "\",\"scopeType\":\""
        + jsonValue(scope.type())
        + "\",\"scopeCode\":\""
        + jsonValue(scope.code())
        + "\",\"sourceDataset\":\""
        + jsonValue(scope.dataset())
        + "\",\"batchId\":\""
        + jsonValue(publication.batch())
        + "\",\"groupsTotal\":"
        + totals.groups()
        + ",\"casesTotal\":"
        + totals.cases()
        + "}";
  }

  private void enqueueReviewNotification(
      UUID revision, BulletinPublication publication, String competence, String fingerprint) {
    if (reviewRecipient == null || reviewRecipient.isBlank()) return;
    String payload =
        "{\"values\":{\"disease\":\""
            + jsonValue(publication.disease())
            + "\",\"competence\":\""
            + jsonValue(competence)
            + "\",\"fingerprint\":\""
            + jsonValue(fingerprint)
            + "\"}}";
    repository.enqueueReviewNotification(
        UUID.randomUUID(), reviewRecipient.trim(), payload, revision);
  }

  private String jsonValue(String value) {
    return value == null ? "" : new String(JsonStringEncoder.getInstance().quoteAsString(value));
  }

  private String sha256(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
