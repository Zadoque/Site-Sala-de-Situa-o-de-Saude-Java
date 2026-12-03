package com.example.nss.institutional.exception;

public class InstitutionalVersionConflictException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InstitutionalVersionConflictException() {
    super("versão da equipe institucional conflitante");
  }
}
