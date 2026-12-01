package br.com.davisoares.bouleplan.application.port.in;

/** The request has no valid session. */
public class AuthenticationRequiredException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public AuthenticationRequiredException() {
    super("Authentication is required");
  }
}
