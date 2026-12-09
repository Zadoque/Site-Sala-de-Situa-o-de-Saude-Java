package com.example.nss.shared.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;

import com.example.nss.shared.security.filter.JwtAuthenticationFilter;
import com.example.nss.shared.security.filter.RequestIdFilter;
import org.junit.jupiter.api.Test;

class SecurityConfigTest {
  @Test
  void securityFiltersAreRegisteredOnlyInsideTheSpringSecurityChain() {
    var config = new SecurityConfig(mock(JwtAuthenticationFilter.class), new RequestIdFilter());

    assertFalse(
        config.jwtFilterServletRegistration(mock(JwtAuthenticationFilter.class)).isEnabled());
    assertFalse(config.requestIdServletRegistration(new RequestIdFilter()).isEnabled());
  }
}
