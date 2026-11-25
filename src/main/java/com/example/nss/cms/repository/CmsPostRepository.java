package com.example.nss.cms.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CmsPostRepository {
  private final JdbcTemplate jdbc;

  public CmsPostRow find(UUID id) {
    return jdbc.queryForObject(
        "SELECT p.id,p.title,p.slug,r.state,r.published_at,p.version,r.body_json::text body "
            + "FROM cms.posts p JOIN cms.post_revisions r ON r.post_id=p.id "
            + "WHERE p.id=? ORDER BY r.revision_number DESC LIMIT 1",
        (rs, row) ->
            new CmsPostRow(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("slug"),
                rs.getString("state"),
                rs.getObject("published_at", java.time.OffsetDateTime.class),
                rs.getLong("version"),
                rs.getString("body")),
        id);
  }

  public Long actorId(String principal) {
    return jdbc.queryForObject(
        "SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
  }

  public void createPost(UUID postId, String slug, long actor, String title) {
    jdbc.update(
        "INSERT INTO cms.posts(id, slug, created_by, title, version) VALUES (?, ?, ?, ?, 0)",
        postId,
        slug,
        actor,
        title);
  }

  public void createDraft(
      UUID revisionId, UUID postId, String title, String body, String checksum, long actor) {
    jdbc.update(
        "INSERT INTO cms.post_revisions(id, post_id, revision_number, title, body_json, content_sha256, state, created_by) "
            + "VALUES (?, ?, 1, ?, ?::jsonb, ?, 'DRAFT', ?)",
        revisionId,
        postId,
        title,
        body,
        checksum,
        actor);
  }

  public void setCurrentDraft(UUID postId, UUID revisionId) {
    jdbc.update(
        "UPDATE cms.posts SET current_draft_revision_id = ?, version = 1 WHERE id = ?",
        revisionId,
        postId);
  }

  public int submitDraft(UUID postId, long version, long actor) {
    return jdbc.update(
        "UPDATE cms.post_revisions r SET state='IN_REVIEW', version=r.version+1 "
            + "FROM cms.posts p WHERE r.id=p.current_draft_revision_id AND p.id=? AND p.version=? "
            + "AND r.created_by=? AND r.state IN ('DRAFT','CHANGES_REQUESTED')",
        postId,
        version,
        actor);
  }

  public int incrementVersion(UUID postId, long version) {
    return jdbc.update(
        "UPDATE cms.posts SET version=version+1 WHERE id=? AND version=?", postId, version);
  }

  public java.util.List<PublishedPostRow> publishedForEdit(UUID postId, long version) {
    return jdbc.query(
        "SELECT p.slug, r.content_sha256 FROM cms.posts p JOIN cms.post_revisions r ON r.id=p.current_published_revision_id "
            + "WHERE p.id=? AND p.version=? AND p.current_draft_revision_id IS NULL AND p.current_published_revision_id IS NOT NULL",
        (rs, row) -> new PublishedPostRow(rs.getString("slug"), rs.getString("content_sha256")),
        postId,
        version);
  }

  public int lockPublishedForCorrection(UUID postId, long version) {
    return jdbc.update(
        "UPDATE cms.posts SET updated_at=updated_at WHERE id=? AND version=? "
            + "AND current_draft_revision_id IS NULL AND current_published_revision_id IS NOT NULL",
        postId,
        version);
  }

  public Integer nextRevisionNumber(UUID postId) {
    return jdbc.queryForObject(
        "SELECT COALESCE(MAX(revision_number),0)+1 FROM cms.post_revisions WHERE post_id=?",
        Integer.class,
        postId);
  }

  public void createCorrectionDraft(
      UUID revisionId,
      UUID postId,
      int revisionNumber,
      String title,
      String body,
      String checksum,
      long actor) {
    jdbc.update(
        "INSERT INTO cms.post_revisions(id, post_id, revision_number, title, body_json, content_sha256, state, created_by) "
            + "VALUES (?, ?, ?, ?, ?::jsonb, ?, 'DRAFT', ?)",
        revisionId,
        postId,
        revisionNumber,
        title,
        body,
        checksum,
        actor);
  }

  public int updateCorrectionPost(UUID postId, UUID revisionId, String title, long version) {
    return jdbc.update(
        "UPDATE cms.posts SET title=?, current_draft_revision_id=?, version=version+1, updated_at=now() WHERE id=? AND version=?",
        title,
        revisionId,
        postId,
        version);
  }

  public int updateDraftRevision(
      UUID postId,
      long version,
      String title,
      String body,
      String checksum,
      boolean chief,
      long actor) {
    return jdbc.update(
        "UPDATE cms.post_revisions r SET title=?, body_json=?::jsonb, content_sha256=?, version=r.version+1 "
            + "FROM cms.posts p WHERE p.id=? AND p.version=? AND r.id=p.current_draft_revision_id "
            + "AND r.state IN ('DRAFT','CHANGES_REQUESTED') AND (? OR r.created_by=?)",
        title,
        body,
        checksum,
        postId,
        version,
        chief,
        actor);
  }

  public int updatePostMetadata(UUID postId, long version, String title, String slug) {
    return jdbc.update(
        "UPDATE cms.posts SET title=?, slug=?, version=version+1, updated_at=now() WHERE id=? AND version=?",
        title,
        slug,
        postId,
        version);
  }

  public java.util.List<UUID> findInReview(UUID postId, long version) {
    return jdbc.query(
        "SELECT r.id FROM cms.posts p JOIN cms.post_revisions r ON r.id=p.current_draft_revision_id "
            + "WHERE p.id=? AND p.version=? AND r.state='IN_REVIEW' FOR UPDATE",
        (rs, row) -> rs.getObject("id", UUID.class),
        postId,
        version);
  }

  public String previousPublishedChecksum(UUID postId) {
    return jdbc
        .query(
            "SELECT r.content_sha256 FROM cms.post_revisions r WHERE r.post_id=? AND r.state='PUBLISHED'",
            (rs, row) -> rs.getString(1),
            postId)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public void supersedePublished(UUID postId) {
    jdbc.update(
        "UPDATE cms.post_revisions SET state='SUPERSEDED' WHERE post_id=? AND state='PUBLISHED'",
        postId);
  }

  public void publishRevision(UUID revisionId, long actor, String reason) {
    jdbc.update(
        "UPDATE cms.post_revisions SET state='PUBLISHED', reviewed_by=?, published_by=?, reviewed_at=now(), published_at=now(), reason=?, version=version+1 WHERE id=?",
        actor,
        actor,
        reason,
        revisionId);
  }

  public int publishPost(UUID postId, UUID revisionId, long version) {
    return jdbc.update(
        "UPDATE cms.posts SET current_published_revision_id=?, current_draft_revision_id=NULL, version=version+1, updated_at=now() WHERE id=? AND version=?",
        revisionId,
        postId,
        version);
  }

  public void updateRevisionDecision(UUID revisionId, String state, long actor, String reason) {
    jdbc.update(
        "UPDATE cms.post_revisions SET state=?, reviewed_by=?, reviewed_at=now(), reason=?, version=version+1 WHERE id=?",
        state,
        actor,
        reason,
        revisionId);
  }

  public int updatePostVersion(UUID postId, long version) {
    return jdbc.update(
        "UPDATE cms.posts SET version=version+1, updated_at=now() WHERE id=? AND version=?",
        postId,
        version);
  }

  public String revisionChecksum(UUID revisionId) {
    return jdbc.queryForObject(
        "SELECT content_sha256 FROM cms.post_revisions WHERE id=?", String.class, revisionId);
  }

  public UUID currentPublishedRevision(UUID postId, long version) {
    return jdbc.queryForObject(
        "SELECT current_published_revision_id FROM cms.posts WHERE id=? AND version=?",
        UUID.class,
        postId,
        version);
  }

  public int unpublishRevision(
      UUID postId, UUID revisionId, long version, long actor, String reason) {
    return jdbc.update(
        "UPDATE cms.post_revisions r SET state='UNPUBLISHED', reviewed_by=?, reviewed_at=now(), reason=?, version=r.version+1 "
            + "FROM cms.posts p WHERE p.id=? AND p.version=? AND r.id=? AND r.state='PUBLISHED'",
        actor,
        reason,
        postId,
        version,
        revisionId);
  }

  public int clearPublished(UUID postId, long version) {
    return jdbc.update(
        "UPDATE cms.posts SET current_published_revision_id=NULL, version=version+1, updated_at=now() WHERE id=? AND version=?",
        postId,
        version);
  }

  public RevisionAuditRow currentDraftAudit(UUID postId) {
    return jdbc.queryForObject(
        "SELECT r.id, r.content_sha256 FROM cms.posts p JOIN cms.post_revisions r ON r.id=p.current_draft_revision_id WHERE p.id=?",
        (rs, row) -> new RevisionAuditRow(rs.getObject(1, UUID.class), rs.getString(2)),
        postId);
  }

  public record PublishedPostRow(String slug, String checksum) {}

  public record RevisionAuditRow(UUID id, String checksum) {}
}
