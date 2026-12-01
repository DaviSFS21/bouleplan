package br.com.davisoares.bouleplan.application.port.in;

import br.com.davisoares.bouleplan.domain.AppUser;

/** Reads the signed-in account. */
public interface GetAccountUseCase {

  /** The current user's account. */
  AppUser current();
}
