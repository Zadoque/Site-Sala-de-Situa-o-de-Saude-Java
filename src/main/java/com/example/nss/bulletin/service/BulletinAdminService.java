package com.example.nss.bulletin.service;

import com.example.nss.bulletin.dto.PublicBulletinPage;
import com.example.nss.bulletin.dto.PublicBulletinResponse;
import com.example.nss.shared.service.CacheEpochService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BulletinAdminService {
  private final JdbcTemplate jdbc;
  private final CacheEpochService cacheEpochs;

  public PublicBulletinPage page(String disease, String competence, int page, int size) {
    if (page < 0 || size < 1 || size > 20) throw new IllegalArgumentException("page/size inválidos");
    String d = disease == null || disease.isBlank() ? null : disease.trim();
    String c = competence == null || competence.isBlank() ? null : competence.trim();
    long total = jdbc.queryForObject("SELECT count(*) FROM bulletins.issues WHERE (? IS NULL OR disease_code=?) AND (? IS NULL OR competence=?)", Long.class,d,d,c,c);
    List<PublicBulletinResponse> items = jdbc.query("SELECT i.id,i.disease_code,i.competence,i.scope_code,COALESCE(r.state,'NONE'),COALESCE(r.source_fingerprint,''),i.source_dataset,i.created_at,i.version FROM bulletins.issues i LEFT JOIN bulletins.revisions r ON r.id=COALESCE(i.current_published_revision_id,(SELECT id FROM bulletins.revisions x WHERE x.issue_id=i.id ORDER BY revision_number DESC LIMIT 1)) WHERE (? IS NULL OR i.disease_code=?) AND (? IS NULL OR i.competence=?) ORDER BY i.competence DESC,i.id DESC LIMIT ? OFFSET ?", (rs,row) -> new PublicBulletinResponse(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getObject(8,java.time.OffsetDateTime.class),rs.getLong(9),"Notificações não equivalem a casos confirmados."),d,d,c,c,size,page*size);
    int pages=(int)Math.ceil(total/(double)size); return new PublicBulletinPage(items,page,size,total,pages,page+1<pages);
  }

  @Transactional
  public PublicBulletinResponse decision(UUID id, String decision, long expectedVersion, String principal) {
    Long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)",Long.class,principal);
    try {
      jdbc.queryForObject("SELECT id FROM bulletins.issues WHERE id=? AND version=? FOR UPDATE",UUID.class,id,expectedVersion);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "versão do boletim conflitante");
    }
    Boolean allowed = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM public.users u WHERE u.id=? AND u.account_type='ADMIN') OR EXISTS (SELECT 1 FROM identity.user_roles ur JOIN identity.roles r ON r.id=ur.role_id WHERE ur.user_id=? AND ur.status='ACTIVE' AND r.code='CHEFE_GERAL') OR EXISTS (SELECT 1 FROM identity.user_grants g JOIN bulletins.issues i ON i.id=? WHERE g.user_id=? AND g.permission_code='bulletin.approve' AND g.status='ACTIVE' AND (g.scope_type IS NULL OR g.scope_type=i.scope_type) AND (g.scope_id IS NULL OR g.scope_id=i.scope_code)) OR EXISTS (SELECT 1 FROM bulletins.approval_delegations d JOIN bulletins.issues i ON i.id=? WHERE d.agent_user_id=? AND d.status='ACTIVE' AND (d.scope_type IS NULL OR d.scope_type=i.scope_type) AND (d.scope_code IS NULL OR d.scope_code=i.scope_code) AND (d.disease_code IS NULL OR d.disease_code=i.disease_code))",Boolean.class,actor,actor,id,actor,id,actor);
    if (!Boolean.TRUE.equals(allowed)) throw new org.springframework.security.access.AccessDeniedException("sem delegação vigente para aprovar boletim");
    String normalized=decision==null?"":decision.trim().toUpperCase();
    if (!List.of("APPROVE","REJECT").contains(normalized)) throw new IllegalArgumentException("decisão inválida");
    UUID revision=jdbc.queryForObject("SELECT id FROM bulletins.revisions WHERE issue_id=? ORDER BY revision_number DESC LIMIT 1",UUID.class,id);
    if ("APPROVE".equals(normalized)) {
      jdbc.update("UPDATE bulletins.revisions SET state='SUPERSEDED' WHERE issue_id=? AND state='PUBLISHED'",id);
      jdbc.update("UPDATE bulletins.revisions SET state='PUBLISHED',approved_by=?,approved_at=now() WHERE id=? AND state='PENDING_REVIEW'",actor,revision);
      jdbc.update("UPDATE bulletins.issues SET current_published_revision_id=?,version=version+1,updated_at=now() WHERE id=? AND version=?",revision,id,expectedVersion);
      cacheEpochs.bump("bulletins");
    } else {
      jdbc.update("UPDATE bulletins.revisions SET state='REJECTED',approved_by=?,approved_at=now() WHERE id=? AND state='PENDING_REVIEW'",actor,revision);
      jdbc.update("UPDATE bulletins.issues SET version=version+1,updated_at=now() WHERE id=? AND version=?",id,expectedVersion);
    }
    return current(id);
  }

  @Transactional public PublicBulletinResponse unpublish(UUID id,long expectedVersion,String principal) {
    jdbc.queryForObject("SELECT id FROM bulletins.issues WHERE id=? AND version=? FOR UPDATE",UUID.class,id,expectedVersion);
    int changed=jdbc.update("UPDATE bulletins.revisions SET state='UNPUBLISHED' WHERE issue_id=? AND state='PUBLISHED'",id);
    if(changed!=1) throw new IllegalStateException("boletim não publicado");
    jdbc.update("UPDATE bulletins.issues SET current_published_revision_id=NULL,version=version+1,updated_at=now() WHERE id=? AND version=?",id,expectedVersion);
    cacheEpochs.bump("bulletins"); return current(id);
  }
  private PublicBulletinResponse current(UUID id) { return jdbc.queryForObject("SELECT i.id,i.disease_code,i.competence,i.scope_code,COALESCE(r.state,'NONE'),COALESCE(r.source_fingerprint,''),i.source_dataset,i.created_at,i.version FROM bulletins.issues i LEFT JOIN bulletins.revisions r ON r.id=COALESCE(i.current_published_revision_id,(SELECT id FROM bulletins.revisions x WHERE x.issue_id=i.id ORDER BY revision_number DESC LIMIT 1)) WHERE i.id=?",(rs,row)->new PublicBulletinResponse(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getObject(8,java.time.OffsetDateTime.class),rs.getLong(9),"Notificações não equivalem a casos confirmados."),id); }
}
