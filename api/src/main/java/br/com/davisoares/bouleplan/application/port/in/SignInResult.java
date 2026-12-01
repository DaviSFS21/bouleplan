package br.com.davisoares.bouleplan.application.port.in;

import br.com.davisoares.bouleplan.domain.AppUser;

/** A completed sign-in: the account, its new raw session token and whether it was just created. */
public record SignInResult(AppUser user, String sessionToken, boolean created) {}
