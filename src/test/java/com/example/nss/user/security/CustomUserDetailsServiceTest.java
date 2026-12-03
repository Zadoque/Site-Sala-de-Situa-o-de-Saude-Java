package com.example.nss.user.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.nss.user.entity.AccountType;
import com.example.nss.user.entity.User;
import com.example.nss.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class CustomUserDetailsServiceTest {
  @Test
  void accountTypeAdminDoesNotCreateARoleAuthority() {
    User user = new User();
    user.setAccountVersion(0L);
    user.setId(2L);
    user.setEmail("legacy-admin@example.com");
    user.setPassword("encoded");
    user.setAccountType(AccountType.ADMIN);
    user.setAtivo(true);

    var details = new VersionedUserDetails(user);

    org.junit.jupiter.api.Assertions.assertTrue(
        details.getAuthorities().stream().noneMatch(a -> a.getAuthority().startsWith("ROLE_")));
  }

  @Test
  void loadsNormalizedActiveUserWithRole() {
    UserRepository repository = mock(UserRepository.class);
    CustomUserDetailsService service = new CustomUserDetailsService(repository);
    User user = new User();
    user.setAccountVersion(0L);
    user.setId(1L);
    user.setEmail("ana@example.com");
    user.setPassword("encoded");
    user.setAccountType(AccountType.ADMIN);
    user.setAtivo(true);
    when(repository.findByEmailIgnoreCase("ana@example.com")).thenReturn(Optional.of(user));
    when(repository.findActiveRoleCodes(1L))
        .thenReturn(java.util.List.of("CHEFE_GERAL", "ANALISTA_DADOS"));
    when(repository.findActiveGrantCodes(1L)).thenReturn(java.util.List.of("map.animal.view"));

    UserDetails details = service.loadUserByUsername(" Ana@Example.COM ");

    assertEquals("ana@example.com", details.getUsername());
    assertEquals("encoded", details.getPassword());
    assertEquals(
        java.util.Set.of("ROLE_CHEFE_GERAL", "ROLE_ANALISTA_DADOS"),
        details.getAuthorities().stream()
            .map(a -> a.getAuthority())
            .filter(a -> a.startsWith("ROLE_"))
            .collect(java.util.stream.Collectors.toSet()));
    org.junit.jupiter.api.Assertions.assertTrue(
        details.getAuthorities().stream()
            .anyMatch(a -> "PERM_map.animal.view".equals(a.getAuthority())));
    org.mockito.Mockito.verify(repository).findByEmailIgnoreCase("ana@example.com");
    verify(repository).findActiveRoleCodes(1L);
    verify(repository).findActiveGrantCodes(1L);
  }

  @Test
  void rejectsAUserWithoutConfiguredPassword() {
    UserRepository repository = mock(UserRepository.class);
    CustomUserDetailsService service = new CustomUserDetailsService(repository);
    User user = new User();
    user.setAccountVersion(0L);
    user.setId(1L);
    user.setEmail("ana@example.com");
    when(repository.findByEmailIgnoreCase("ana@example.com")).thenReturn(Optional.of(user));

    assertThrows(
        UsernameNotFoundException.class, () -> service.loadUserByUsername("ana@example.com"));
  }

  @Test
  void rejectsAnUnknownUser() {
    UserRepository repository = mock(UserRepository.class);
    CustomUserDetailsService service = new CustomUserDetailsService(repository);
    when(repository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

    assertThrows(
        UsernameNotFoundException.class, () -> service.loadUserByUsername("missing@example.com"));
  }
}
