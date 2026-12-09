package com.example.nss.shared.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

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

  @Test
  void preservesCommonExceptionStatusAndHidesUnexpectedDetails() {
    var handler = new GlobalExceptionHandler(mock(ObjectProvider.class));
    var request = new MockHttpServletRequest("GET", "/api/test");

    assertEquals(HttpStatus.CONFLICT, handler.handleIdempotencyConflict(request).getStatusCode());
    assertEquals(
        HttpStatus.SERVICE_UNAVAILABLE,
        handler
            .handleMetadataUnavailable(new MetadataCatalogUnavailableException("offline"), request)
            .getStatusCode());
    assertEquals(HttpStatus.UNAUTHORIZED, handler.handleBadCredentials(request).getStatusCode());
    assertEquals(HttpStatus.BAD_REQUEST, handler.handleUnreadableBody(request).getStatusCode());
    assertEquals(HttpStatus.UNAUTHORIZED, handler.handleAuthentication(request).getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, handler.handleAuthorizationDenied(request).getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, handler.handleServiceAccessDenied(request).getStatusCode());
    assertEquals(
        HttpStatus.NOT_FOUND,
        handler
            .handleResponseStatus(new ResponseStatusException(HttpStatus.NOT_FOUND), request)
            .getStatusCode());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        handler
            .handleResponseStatus(new ResponseStatusException(HttpStatus.BAD_REQUEST), request)
            .getStatusCode());
    assertEquals(
        HttpStatus.INTERNAL_SERVER_ERROR,
        handler.handleAuthenticationService(request).getStatusCode());
    assertEquals(HttpStatus.CONFLICT, handler.handleConflict(request).getStatusCode());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        handler.handleArgument(new IllegalArgumentException("bad input"), request).getStatusCode());
    assertEquals(
        HttpStatus.BAD_GATEWAY,
        handler
            .handleMailDelivery(new MailDeliveryException(new RuntimeException()), request)
            .getStatusCode());
    assertEquals(
        HttpStatus.NOT_FOUND,
        handler.handleNotFound(new Exception("missing"), request).getStatusCode());
    assertEquals(
        HttpStatus.CONFLICT,
        handler.handleConcurrentUpdate(new Exception("stale"), request).getStatusCode());

    var unexpected = handler.handleOther(new IllegalStateException("secret detail"), request);
    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, unexpected.getStatusCode());
    assertEquals("Erro interno ao processar a solicitação", unexpected.getBody().message());
  }
}
