package com.example.nss.user.exception;

public class AccessVerificationExpiredException extends RuntimeException {
  public AccessVerificationExpiredException() {
    super("Token de confirmação expirado ou inválido");
  }
}
