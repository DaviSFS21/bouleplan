package br.com.davisoares.bouleplan.application.port.in;

/** Too many sign-in attempts from the same address or for the same email. */
public class RateLimitedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public RateLimitedException() {
    super("Too many sign-in attempts");
  }
}
