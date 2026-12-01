package br.com.davisoares.bouleplan.adapter.in.rest;

import br.com.davisoares.bouleplan.domain.LoginToken;
import io.quarkus.hibernate.orm.panache.Panache;
import io.quarkus.narayana.jta.QuarkusTransaction;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Direct database access for the sign-in tests. */
public final class TestTokens {

  private TestTokens() {}

  /** Stores a token with a known raw value, as if an email had carried it. */
  public static void insert(String email, String rawToken, String rawCode) {
    QuarkusTransaction.requiringNew()
        .run(() ->
            LoginToken.issue(email, rawToken, rawCode, OffsetDateTime.now(java.time.ZoneOffset.UTC))
                .persist());
  }

  /** Whether the account has a pending deletion. */
  public static boolean deletionRequested(UUID userId) {
    return (boolean)
        QuarkusTransaction.requiringNew()
            .call(() ->
                Panache.getEntityManager()
                    .createNativeQuery(
                        "select deletion_requested_at is not null from app_user where id = ?1")
                    .setParameter(1, userId)
                    .getSingleResult());
  }

  /** How many sign-in tokens were issued to the email. */
  public static long tokenRows(String email) {
    return ((Number)
            QuarkusTransaction.requiringNew()
                .call(() ->
                    Panache.getEntityManager()
                        .createNativeQuery("select count(*) from login_token where email = ?1")
                        .setParameter(1, email)
                        .getSingleResult()))
        .longValue();
  }

  /** Whether the account row exists. */
  public static boolean userExists(UUID userId) {
    return ((Number)
                QuarkusTransaction.requiringNew()
                    .call(() ->
                        Panache.getEntityManager()
                            .createNativeQuery("select count(*) from app_user where id = ?1")
                            .setParameter(1, userId)
                            .getSingleResult()))
            .longValue()
        > 0;
  }

  /** How many accounts have the email. */
  public static long usersWithEmail(String email) {
    return ((Number)
            QuarkusTransaction.requiringNew()
                .call(() ->
                    Panache.getEntityManager()
                        .createNativeQuery("select count(*) from app_user where email = ?1")
                        .setParameter(1, email)
                        .getSingleResult()))
        .longValue();
  }

  /** The wrong codes guessed over every token of the email. */
  public static long attemptsOf(String email) {
    return ((Number)
            QuarkusTransaction.requiringNew()
                .call(() ->
                    Panache.getEntityManager()
                        .createNativeQuery(
                            "select coalesce(sum(attempts), 0) from login_token where email = ?1")
                        .setParameter(1, email)
                        .getSingleResult()))
        .longValue();
  }
}
