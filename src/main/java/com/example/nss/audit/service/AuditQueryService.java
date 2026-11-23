package com.example.nss.audit.service;

import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditQueryService {
  private final JdbcTemplate jdbc;
  public Page page(Long requestedActor, String action, int page, int size, String principal, boolean chief) {
    if (page < 0 || size < 1 || size > 20) throw new IllegalArgumentException("page/size inválidos");
    long actor = jdbc.queryForObject("SELECT id FROM public.users WHERE lower(email)=lower(?)", Long.class, principal);
    long target = chief && requestedActor != null ? requestedActor : actor;
    String event = action == null || action.isBlank() ? null : action.trim();
    long total = jdbc.queryForObject("SELECT count(*) FROM audit.user_activity_events WHERE actor_user_id=? AND (CAST(? AS text) IS NULL OR event_code=?)", Long.class, target, event, event);
    List<AuditEvent> items = jdbc.query("SELECT id,event_code,result,resource_type,resource_id,occurred_at FROM audit.user_activity_events WHERE actor_user_id=? AND (CAST(? AS text) IS NULL OR event_code=?) ORDER BY occurred_at DESC,id DESC LIMIT ? OFFSET ?", (rs,row) -> new AuditEvent(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getObject(6,OffsetDateTime.class)), target,event,event,size,page*size);
    int pages = (int)Math.ceil(total/(double)size);
    return new Page(items,page,size,total,pages,page+1<pages);
  }
  public record AuditEvent(long id,String action,String result,String targetType,String targetId,OffsetDateTime occurredAt) {}
  public record Page(List<AuditEvent> items,int page,int size,long totalElements,int totalPages,boolean hasNext) {}
}
