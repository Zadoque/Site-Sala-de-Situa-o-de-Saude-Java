package com.example.nss.contracts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.example.nss.analytics.exception.AnalyticsExceptionHandler;
import com.example.nss.analytics.exception.InvalidFilterException;
import com.example.nss.cms.exception.CmsExceptionHandler;
import com.example.nss.cms.exception.CmsVersionConflictException;
import com.example.nss.institutional.exception.InstitutionalExceptionHandler;
import com.example.nss.institutional.exception.InstitutionalNotFoundException;
import com.example.nss.institutional.exception.InstitutionalVersionConflictException;
import com.example.nss.municipal.dto.response.DuplicateUploadErrorResponse;
import com.example.nss.municipal.exception.DuplicateUploadException;
import com.example.nss.municipal.exception.MunicipalExceptionHandler;
import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.exception.AuthStoreUnavailableException;
import com.example.nss.shared.exception.RateLimitExceededException;
import com.example.nss.shared.security.filter.RequestIdFilter;
import com.example.nss.user.exception.AccessRequestTrackingNotFoundException;
import com.example.nss.user.exception.AccessVerificationExpiredException;
import com.example.nss.user.exception.ActiveSessionException;
import com.example.nss.user.exception.LastChiefProtectedException;
import com.example.nss.user.exception.StepUpRequiredException;
import com.example.nss.user.exception.UserExceptionHandler;
import com.example.nss.veterinary.exception.ClinicVersionConflictException;
import com.example.nss.veterinary.exception.VeterinaryExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.annotation.ExceptionHandlerMethodResolver;

class FeatureExceptionHandlerContractTest {
  private static final String REQUEST_ID = "contract-request-17";
  private static final String PATH = "/api/v1/contract";

  @Test
  void mapsAnalyticsFilterFailure() {
    assertMapping(AnalyticsExceptionHandler.class, InvalidFilterException.class, "invalidFilter");
    assertError(
        new AnalyticsExceptionHandler()
            .invalidFilter(new InvalidFilterException("invalid period"), request()),
        HttpStatus.BAD_REQUEST,
        "INVALID_FILTER",
        "invalid period");
  }

  @Test
  void mapsCmsAndInstitutionalNotFoundAndVersionConflicts() {
    assertMapping(CmsExceptionHandler.class, CmsVersionConflictException.class, "versionConflict");
    assertError(
        new CmsExceptionHandler().versionConflict(request()),
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A notícia foi alterada; recarregue e tente novamente");
    InstitutionalExceptionHandler handler = new InstitutionalExceptionHandler();
    assertMapping(
        InstitutionalExceptionHandler.class,
        InstitutionalNotFoundException.class,
        "contentNotFound");
    assertMapping(
        InstitutionalExceptionHandler.class,
        InstitutionalVersionConflictException.class,
        "versionConflict");
    assertError(
        handler.contentNotFound(new InstitutionalNotFoundException("Página ausente"), request()),
        HttpStatus.NOT_FOUND,
        "NOT_FOUND",
        "Página ausente");
    assertError(
        handler.versionConflict(request()),
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A página institucional foi alterada; recarregue e tente novamente");
  }

  @Test
  void mapsDuplicateMunicipalUploadWithItsIdentifierAndRequestId() {
    assertMapping(
        MunicipalExceptionHandler.class, DuplicateUploadException.class, "handleDuplicateUpload");
    UUID existingId = UUID.fromString("36e8b7f7-e99a-4553-8d06-286f013af8e4");
    ResponseEntity<DuplicateUploadErrorResponse> response =
        new MunicipalExceptionHandler()
            .handleDuplicateUpload(new DuplicateUploadException(existingId), request());

    assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    assertNotNull(response.getBody().timestamp());
    assertEquals(409, response.getBody().status());
    assertEquals("DUPLICATE_UPLOAD", response.getBody().code());
    assertEquals(existingId, response.getBody().existingUploadId());
    assertEquals(PATH, response.getBody().path());
    assertEquals(REQUEST_ID, response.getBody().requestId());
  }

  @Test
  void mapsUserExceptionCodesStatusesAndRateLimitHeaders() {
    UserExceptionHandler handler = new UserExceptionHandler();
    assertMapping(
        UserExceptionHandler.class,
        AccessRequestTrackingNotFoundException.class,
        "trackingNotFound");
    assertMapping(UserExceptionHandler.class, ActiveSessionException.class, "activeSession");
    assertMapping(
        UserExceptionHandler.class,
        AccessVerificationExpiredException.class,
        "verificationExpired");
    assertMapping(
        UserExceptionHandler.class, AuthStoreUnavailableException.class, "authUnavailable");
    assertMapping(UserExceptionHandler.class, RateLimitExceededException.class, "rateLimited");
    assertMapping(
        UserExceptionHandler.class, LastChiefProtectedException.class, "lastChiefProtected");
    assertMapping(UserExceptionHandler.class, StepUpRequiredException.class, "stepUpRequired");
    assertError(
        handler.trackingNotFound(request()),
        HttpStatus.NOT_FOUND,
        "ACCESS_REQUEST_NOT_FOUND",
        "Solicitação não encontrada");
    assertError(
        handler.activeSession(new ActiveSessionException(), request()),
        HttpStatus.CONFLICT,
        "ACTIVE_SESSION",
        new ActiveSessionException().getMessage());
    assertError(
        handler.verificationExpired(new AccessVerificationExpiredException(), request()),
        HttpStatus.GONE,
        "TOKEN_EXPIRED",
        new AccessVerificationExpiredException().getMessage());
    assertError(
        handler.authUnavailable(request()),
        HttpStatus.SERVICE_UNAVAILABLE,
        "AUTH_UNAVAILABLE",
        "Autenticação temporariamente indisponível");
    ResponseEntity<ErrorResponse> limited =
        handler.rateLimited(new RateLimitExceededException(37), request());
    assertError(
        limited,
        HttpStatus.TOO_MANY_REQUESTS,
        "RATE_LIMITED",
        "Muitas tentativas. Aguarde antes de tentar novamente.");
    assertEquals("37", limited.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
    assertEquals("no-store", limited.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
    assertError(
        handler.lastChiefProtected(request()),
        HttpStatus.CONFLICT,
        "LAST_CHIEF_PROTECTED",
        "A última conta Chefe Geral ativa não pode ser removida");
    assertError(
        handler.stepUpRequired(new StepUpRequiredException(), request()),
        HttpStatus.FORBIDDEN,
        "STEP_UP_REQUIRED",
        new StepUpRequiredException().getMessage());
  }

  @Test
  void mapsVeterinaryVersionConflict() {
    assertMapping(
        VeterinaryExceptionHandler.class, ClinicVersionConflictException.class, "clinicConflict");
    assertError(
        new VeterinaryExceptionHandler().clinicConflict(request()),
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A clínica foi alterada; recarregue e tente novamente");
  }

  private static HttpServletRequest request() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", PATH);
    request.setAttribute(RequestIdFilter.ATTRIBUTE, REQUEST_ID);
    return request;
  }

  private static void assertMapping(
      Class<?> handler, Class<? extends Throwable> exception, String expectedMethod) {
    var method =
        new ExceptionHandlerMethodResolver(handler).resolveMethodByExceptionType(exception);
    assertNotNull(method);
    assertEquals(expectedMethod, method.getName());
  }

  private static void assertError(
      ResponseEntity<ErrorResponse> response, HttpStatus status, String code, String message) {
    assertEquals(status, response.getStatusCode());
    assertEquals(status.value(), response.getBody().status());
    assertEquals(code, response.getBody().code());
    assertEquals(message, response.getBody().message());
    assertEquals(PATH, response.getBody().path());
    assertEquals(REQUEST_ID, response.getBody().requestId());
  }
}
