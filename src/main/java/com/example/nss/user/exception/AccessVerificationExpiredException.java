package com.example.nss.user.exception;

public class AccessVerificationExpiredException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public AccessVerificationExpiredException() {
    super("Token de confirmação expirado ou inválido");
  }

}
