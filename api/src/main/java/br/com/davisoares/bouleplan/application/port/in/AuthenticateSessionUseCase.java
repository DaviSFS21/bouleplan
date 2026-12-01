package br.com.davisoares.bouleplan.application.port.in;

import java.util.Optional;

/** Resolves a session cookie into the user it belongs to. */
public interface AuthenticateSessionUseCase {

  /** The session of a raw cookie token, if it exists and has not expired; slides its expiry. */
  Optional<AuthenticatedSession> authenticate(String sessionToken);
}
