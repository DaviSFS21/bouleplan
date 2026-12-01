package br.com.davisoares.bouleplan.adapter.out.persistence;

import br.com.davisoares.bouleplan.application.port.out.EmailLock;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;

/** Takes a transaction-scoped advisory lock keyed by the email, so no row has to exist yet. */
@ApplicationScoped
public class PostgresEmailLock implements EmailLock {

  private final EntityManager entityManager;

  /** Wires the entity manager. */
  public PostgresEmailLock(EntityManager entityManager) {
    this.entityManager = entityManager;
  }

  @Override
  public void lock(String normalizedEmail) {
    entityManager
        .createNativeQuery(
            "select count(*) from (select pg_advisory_xact_lock(hashtext(?1))) locked")
        .setParameter(1, normalizedEmail)
        .getSingleResult();
  }
}
