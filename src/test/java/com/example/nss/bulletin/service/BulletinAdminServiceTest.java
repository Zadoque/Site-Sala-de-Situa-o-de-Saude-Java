package com.example.nss.bulletin.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.nss.shared.service.CacheEpochService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

class BulletinAdminServiceTest {
  @Test
  void agentWithoutActiveApprovalGrantCannotDecide() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(7L);
    when(jdbc.queryForObject(anyString(), eq(UUID.class), any(Object[].class))).thenReturn(UUID.randomUUID());
    when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(false);

    assertThrows(AccessDeniedException.class,
        () -> new BulletinAdminService(jdbc, mock(CacheEpochService.class))
            .decision(UUID.randomUUID(), "APPROVE", 1L, "agent@example.com"));
  }
}
