package com.example.nss.veterinary.exception;

import com.example.nss.shared.dto.response.ErrorResponse;
import com.example.nss.shared.exception.ErrorResponseFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.example.nss.veterinary")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class VeterinaryExceptionHandler {
  @ExceptionHandler(ClinicVersionConflictException.class)
  public ResponseEntity<ErrorResponse> clinicConflict(HttpServletRequest request) {
    return ErrorResponseFactory.response(
        HttpStatus.CONFLICT,
        "VERSION_CONFLICT",
        "A clínica foi alterada; recarregue e tente novamente",
        request);
  }
}
