package br.com.davisoares.bouleplan.application.port.out;

import java.util.UUID;

/** Hard-deletes an account with everything it owns. */
public interface UserDataPurge {

  /** Deletes the user and all their data in foreign-key order. */
  void purge(UUID userId);
}
