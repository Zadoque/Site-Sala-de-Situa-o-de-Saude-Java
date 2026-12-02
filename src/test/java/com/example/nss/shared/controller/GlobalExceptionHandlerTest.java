package com.example.nss.shared.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.example.nss.shared.exception.ServiceFailure;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerTest {
  @Test
  @SuppressWarnings("unchecked")
  void mapsServiceFailuresToTheSameHttpStatuses() {
    var handler = new GlobalExceptionHandler(mock(ObjectProvider.class));
    Map<ServiceFailure.Kind, HttpStatus> expected =
        Map.of(
            ServiceFailure.Kind.INPUT_REJECTED, HttpStatus.BAD_REQUEST,
            ServiceFailure.Kind.MISSING_RESOURCE, HttpStatus.NOT_FOUND,
            ServiceFailure.Kind.STATE_CONFLICT, HttpStatus.CONFLICT,
            ServiceFailure.Kind.PAYLOAD_TOO_LARGE, HttpStatus.PAYLOAD_TOO_LARGE,
            ServiceFailure.Kind.CONTENT_INVALID, HttpStatus.UNPROCESSABLE_ENTITY,
            ServiceFailure.Kind.STORAGE_FAILURE, HttpStatus.INTERNAL_SERVER_ERROR,
            ServiceFailure.Kind.DEPENDENCY_UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
    HttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");

    expected.forEach(
        (kind, status) -> {
          var response =
              handler.handleServiceFailure(new ServiceFailure(kind, "failure detail"), request);
          assertEquals(status, response.getStatusCode());
          assertEquals(status.value(), response.getBody().status());
          assertEquals("failure detail", response.getBody().message());
          assertEquals(
              status == HttpStatus.NOT_FOUND
                  ? "NOT_FOUND"
                  : status == HttpStatus.BAD_REQUEST ? "INVALID_REQUEST" : "HTTP_ERROR",
              response.getBody().code());
        });
  }
}
