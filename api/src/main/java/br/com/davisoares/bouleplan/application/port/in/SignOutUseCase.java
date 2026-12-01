package br.com.davisoares.bouleplan.application.port.in;

/** Ends sessions. */
public interface SignOutUseCase {

  /** Revokes the session of a raw cookie token. */
  void signOut(String sessionToken);

  /** Revokes every session of the current user. */
  void signOutEverywhere();
}
