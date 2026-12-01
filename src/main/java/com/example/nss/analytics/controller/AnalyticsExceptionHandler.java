package com.example.nss.analytics.controller;

import com.example.nss.analytics.exception.InvalidFilterException;
import com.example.nss.shared.controller.ErrorResponseFactory;
import com.example.nss.shared.dto.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.nss.analytics")
public class AnalyticsExceptionHandler {
  @ExceptionHandler(InvalidFilterException.class)
  public ResponseEntity<ErrorResponse> invalidFilter(
      InvalidFilterException exception, HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.BAD_REQUEST, "INVALID_FILTER", exception.getMessage(), request);
  }
}
