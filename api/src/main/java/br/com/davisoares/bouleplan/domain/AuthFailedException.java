package br.com.davisoares.bouleplan.domain;

/** A sign-in token or code that cannot be accepted. */
public class AuthFailedException extends DomainRuleViolation {

  private static final long serialVersionUID = 1L;

  /** Code of a token or code that is wrong, used or out of attempts. */
  public static final String CODE_INVALID = "auth.code.invalid";

  /** Code of a token or code past its expiry. */
  public static final String CODE_EXPIRED = "auth.code.expired";

  /** Creates the exception with {@link #CODE_INVALID} or {@link #CODE_EXPIRED}. */
  public AuthFailedException(String code, String message) {
    super(code, message);
  }

  /** A wrong, used or exhausted token or code. */
  public static AuthFailedException invalid() {
    return new AuthFailedException(CODE_INVALID, "The sign-in token or code is not valid");
  }

  /** A token or code past its expiry. */
  public static AuthFailedException expired() {
    return new AuthFailedException(CODE_EXPIRED, "The sign-in token or code has expired");
  }
}
