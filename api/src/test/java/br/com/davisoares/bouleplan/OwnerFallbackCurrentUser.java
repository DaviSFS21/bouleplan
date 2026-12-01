package br.com.davisoares.bouleplan;

import br.com.davisoares.bouleplan.adapter.out.identity.SessionCurrentUser;
import br.com.davisoares.bouleplan.application.port.in.AuthenticationRequiredException;
import br.com.davisoares.bouleplan.application.port.out.CurrentUser;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.ContextNotActiveException;
import jakarta.enterprise.inject.Alternative;
import java.util.UUID;

/**
 * Lets tests call use cases outside an HTTP request, as the owner. In a real request the session
 * decides, and the HTTP layer answers 401 before any use case runs without one.
 */
@Alternative
@Priority(1)
@ApplicationScoped
public class OwnerFallbackCurrentUser implements CurrentUser {

  private final SessionCurrentUser session;

  /** Wires the production implementation. */
  public OwnerFallbackCurrentUser(SessionCurrentUser session) {
    this.session = session;
  }

  @Override
  public UUID id() {
    UUID id;
    try {
      id = session.id();
    } catch (ContextNotActiveException | AuthenticationRequiredException e) {
      id = TestUsers.OWNER_ID;
    }
    return id;
  }
}
