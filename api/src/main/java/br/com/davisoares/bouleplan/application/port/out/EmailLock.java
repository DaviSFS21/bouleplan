package br.com.davisoares.bouleplan.application.port.out;

/** Serializes work per email address for the duration of the current transaction. */
public interface EmailLock {

  /** Blocks until the address's lock is held; released when the transaction ends. */
  void lock(String normalizedEmail);
}
