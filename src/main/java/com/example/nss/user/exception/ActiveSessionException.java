package com.example.nss.user.exception;

/** Signals that the account already owns the single permitted active session. */
public class ActiveSessionException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public ActiveSessionException() {
    super("Este usuário já está conectado em outra sessão. Escolha se deseja encerrá-la.");
  }

}
