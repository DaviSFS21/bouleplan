package br.com.davisoares.bouleplan.application.port.in;

/** A new account was refused because sign-up is invite-only and the email is not invited. */
public class SignUpNotAllowedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public SignUpNotAllowedException() {
    super("Sign-up is by invitation only");
  }
}
