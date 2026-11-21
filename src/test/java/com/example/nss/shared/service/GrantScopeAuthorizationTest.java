package com.example.nss.shared.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.example.nss.analytics.entity.EpidemiologyFilter;
import com.example.nss.user.entity.User;
import com.example.nss.user.security.VersionedUserDetails;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class GrantScopeAuthorizationTest {
  private final JdbcTemplate jdbc = org.mockito.Mockito.mock(JdbcTemplate.class);
  private final GrantScopeAuthorization authorization = new GrantScopeAuthorization(jdbc);

  @Test
  void acceptsMunicipalityGrantAndRejectsAnotherMunicipality() {
    when(jdbc.queryForList(any(String.class), eq(String.class), eq(7L), eq("map.human.view")))
        .thenReturn(List.of("MUNICIPALITY:3301009"));
    var auth = new UsernamePasswordAuthenticationToken(details(), null, details().getAuthorities());
    var filter = new EpidemiologyFilter("DENG", 2026, null, null, null, "3301009", null, null, null);
    assertDoesNotThrow(() -> authorization.requireHuman(auth, filter));
    var other = new EpidemiologyFilter("DENG", 2026, null, null, null, "3302403", null, null, null);
    assertThrows(AccessDeniedException.class, () -> authorization.requireHuman(auth, other));
  }

  private VersionedUserDetails details() {
    User user = new User();
    user.setId(7L);
    user.setEmail("analyst@nss.test");
    user.setPassword("encoded");
    user.setAccountVersion(0L);
    return new VersionedUserDetails(user, List.of(), List.of("map.human.view"));
  }
}
