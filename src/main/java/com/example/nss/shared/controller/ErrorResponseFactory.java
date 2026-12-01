package com.example.nss.shared.controller;

import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.security.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

public final class ErrorResponseFactory {
  private ErrorResponseFactory() {}

  public static ResponseEntity<ErrorResponse> response(
      HttpStatus status, String code, String message, HttpServletRequest request) {
    return ResponseEntity.status(status).body(body(status, code, message, request));
  }

  public static ErrorResponse body(
      HttpStatus status, String code, String message, HttpServletRequest request) {
    return new ErrorResponse(
        Instant.now(),
        status.value(),
        code,
        message,
        request.getRequestURI(),
        request.getAttribute(RequestIdFilter.ATTRIBUTE) instanceof String id
            ? id
            : UUID.randomUUID().toString());
  }
}
