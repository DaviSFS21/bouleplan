package br.com.davisoares.bouleplan.application.port.in;

/** The Google sign-in could not be completed: a bad state, code or ID token. */
public class GoogleSignInException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception with the reason, for the log only. */
  public GoogleSignInException(String message) {
    super(message);
  }

  /** Creates the exception with the reason and its cause. */
  public GoogleSignInException(String message, Throwable cause) {
    super(message, cause);
  }
}
