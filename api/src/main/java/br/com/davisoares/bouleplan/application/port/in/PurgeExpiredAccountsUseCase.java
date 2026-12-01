package br.com.davisoares.bouleplan.application.port.in;

/** Housekeeping that removes what has run out. */
public interface PurgeExpiredAccountsUseCase {

  /**
   * Hard-deletes the accounts whose deletion was requested more than 30 days ago, with all their
   * data, and drops expired sessions and old sign-in tokens.
   *
   * @return the number of accounts deleted
   */
  int purge();
}
