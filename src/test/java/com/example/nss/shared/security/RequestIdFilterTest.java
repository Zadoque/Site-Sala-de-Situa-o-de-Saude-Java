package com.example.nss.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {
  private final RequestIdFilter filter = new RequestIdFilter();

  @Test
  void preservesSafeIncomingIdOnRequestAndResponse() throws Exception {
    var request = new MockHttpServletRequest();
    request.addHeader("X-Request-Id", "nss-test-42");
    var response = new MockHttpServletResponse();
    filter.doFilter(request, response, (req, res) -> assertEquals("nss-test-42", req.getAttribute(RequestIdFilter.ATTRIBUTE)));
    assertEquals("nss-test-42", response.getHeader("X-Request-Id"));
  }

  @Test
  void replacesInvalidOrMissingIdWithUuid() throws Exception {
    var request = new MockHttpServletRequest();
    request.addHeader("X-Request-Id", "bad value\r\n");
    var response = new MockHttpServletResponse();
    filter.doFilter(request, response, (req, res) -> { });
    String value = response.getHeader("X-Request-Id");
    assertNotEquals("bad value\r\n", value);
    assertTrue(value.matches("[0-9a-f-]{36}"));
  }
}
