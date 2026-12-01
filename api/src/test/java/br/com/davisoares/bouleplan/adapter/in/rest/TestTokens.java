package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.domain.LoginToken;
import io.quarkus.hibernate.orm.panache.Panache;
import io.quarkus.narayana.jta.QuarkusTransaction;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Direct database access for the sign-in tests. */
final class TestTokens {

  private TestTokens() {}

  /** Stores a token with a known raw value, as if an email had carried it. */
  static void insert(String email, String rawToken, String rawCode) {
    QuarkusTransaction.requiringNew()
        .run(() -> LoginToken.issue(email, rawToken, rawCode, OffsetDateTime.now()).persist());
  }

  static boolean deletionRequested(UUID userId) {
    return (boolean)
        QuarkusTransaction.requiringNew()
            .call(() ->
                Panache.getEntityManager()
                    .createNativeQuery(
                        "select deletion_requested_at is not null from app_user where id = ?1")
                    .setParameter(1, userId)
                    .getSingleResult());
  }
}
