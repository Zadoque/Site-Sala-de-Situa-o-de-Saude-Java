package com.example.nss.institutional.exception;

public class InstitutionalContentNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InstitutionalContentNotFoundException(Throwable cause) {
    super("página Sobre não publicada", cause);
  }
}
