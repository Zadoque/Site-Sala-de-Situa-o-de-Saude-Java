package com.example.nss.institutional.controller;

import com.example.nss.institutional.exception.InstitutionalVersionConflictException;
import com.example.nss.institutional.exception.InstitutionalNotFoundException;
import com.example.nss.shared.controller.ErrorResponseFactory;
import com.example.nss.shared.dto.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.nss.institutional")
public class InstitutionalExceptionHandler {
  @ExceptionHandler(InstitutionalNotFoundException.class)
  public ResponseEntity<ErrorResponse> contentNotFound(
      InstitutionalNotFoundException exception, HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.NOT_FOUND, "NOT_FOUND", exception.getMessage(), request);
  }

  @ExceptionHandler(InstitutionalVersionConflictException.class)
  public ResponseEntity<ErrorResponse> versionConflict(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A página institucional foi alterada; recarregue e tente novamente",
        request);
  }
}
