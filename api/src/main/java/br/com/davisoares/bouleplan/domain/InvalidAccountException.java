package br.com.davisoares.bouleplan.domain;

/** Thrown when an account detail breaks a rule. */
public class InvalidAccountException extends DomainRuleViolation {

  private static final long serialVersionUID = 1L;

  /** Creates the exception with the code and message of the violated rule. */
  public InvalidAccountException(String code, String message) {
    super(code, message);
  }
}
