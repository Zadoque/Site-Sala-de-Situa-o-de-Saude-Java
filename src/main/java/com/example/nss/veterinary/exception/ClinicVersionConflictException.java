package com.example.nss.veterinary.exception;

public class ClinicVersionConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ClinicVersionConflictException() {}

  public ClinicVersionConflictException(Throwable cause) {
    super(cause);
  }

}
