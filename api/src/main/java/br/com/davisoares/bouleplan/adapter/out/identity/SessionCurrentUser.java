package br.com.davisoares.bouleplan.adapter.out.identity;

import br.com.davisoares.bouleplan.application.port.in.AuthenticationRequiredException;
import br.com.davisoares.bouleplan.application.port.out.CurrentUser;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import java.util.UUID;

/** The user of the session that authenticated the request; the principal name is the user id. */
@RequestScoped
public class SessionCurrentUser implements CurrentUser {

  private final SecurityIdentity identity;

  /** Wires the identity that the session mechanism built for the request. */
  public SessionCurrentUser(SecurityIdentity identity) {
    this.identity = identity;
  }

  @Override
  public UUID id() {
    if (identity.isAnonymous()) {
      throw new AuthenticationRequiredException();
    }
    return UUID.fromString(identity.getPrincipal().getName());
  }
}
