package com.example.nss.institutional.exception;

public class InstitutionalNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InstitutionalNotFoundException(String message, Throwable cause) {
    super(message, cause);
  }

  public InstitutionalNotFoundException(String message) {
    super(message);
  }
}
