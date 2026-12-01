package br.com.davisoares.bouleplan.application.port.in;

/** Deactivates the signed-in account. */
public interface DeleteAccountUseCase {

  /** Marks the account for deletion and revokes all its sessions. */
  void requestDeletion();
}
