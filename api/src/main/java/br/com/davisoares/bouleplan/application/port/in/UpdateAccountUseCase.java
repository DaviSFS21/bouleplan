package br.com.davisoares.bouleplan.application.port.in;

import br.com.davisoares.bouleplan.domain.AppUser;

/** Changes the signed-in account. */
public interface UpdateAccountUseCase {

  /** Renames the current user. */
  AppUser rename(String name);
}
