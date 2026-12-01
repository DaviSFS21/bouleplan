package br.com.davisoares.bouleplan.application.service;

/** Who may create an account. */
public enum SignUpMode {
  /** Only the invited emails. */
  INVITE,
  /** Anyone with a verified email. */
  OPEN
}
