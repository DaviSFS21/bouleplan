package br.com.davisoares.bouleplan;

import br.com.davisoares.bouleplan.domain.Secrets;
import io.quarkus.hibernate.orm.panache.Panache;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.filter.Filter;
import io.restassured.specification.RequestSpecification;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/** Accounts and sessions for tests, created straight in the database. */
public final class TestUsers {

  /** The seeded owner, who owns the data of every test that does not say otherwise. */
  public static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

  public static final String OWNER_EMAIL = "owner@example.test";

  /** The origin the API accepts on unsafe methods in tests. */
  public static final String ORIGIN = "http://localhost:3000";

  public static final String SESSION_COOKIE = "__Host-bp_session";

  private static final String OWNER_TOKEN = "owner-session-token-for-tests";

  /** An account with a live session. */
  public record TestUser(UUID id, String email, String token) {

    /** A request specification that sends this user's session and the web app's origin. */
    public RequestSpecification spec() {
      return specFor(token);
    }
  }

  private TestUsers() {}

  /** Request specification with a session token and the allowed origin. */
  public static RequestSpecification specFor(String token) {
    return new RequestSpecBuilder()
        .addCookie(SESSION_COOKIE, token)
        .addHeader("Origin", ORIGIN)
        .build();
  }

  /** A filter that sends the owner's session and the allowed origin with every request. */
  public static Filter ownerFilter() {
    return (request, response, context) -> {
      request.cookie(SESSION_COOKIE, OWNER_TOKEN);
      request.header("Origin", ORIGIN);
      return context.next(request, response);
    };
  }

  /** Makes sure the owner has a live session with the well-known token. */
  public static void ensureOwnerSession() {
    insertSession(OWNER_ID, OWNER_TOKEN);
  }

  /** Creates an account and a session for it. */
  public static TestUser create(String name, String email) {
    UUID id = UUID.randomUUID();
    String token = Secrets.newToken();
    QuarkusTransaction.requiringNew()
        .run(() -> {
          Panache.getEntityManager()
              .createNativeQuery("insert into app_user (id, name, email) values (?1, ?2, ?3)")
              .setParameter(1, id)
              .setParameter(2, name)
              .setParameter(3, email)
              .executeUpdate();
        });
    insertSession(id, token);
    return new TestUser(id, email, token);
  }

  /** Opens another session for an existing account and returns its raw token. */
  public static String openSession(UUID userId) {
    String token = Secrets.newToken();
    insertSession(userId, token);
    return token;
  }

  private static void insertSession(UUID userId, String token) {
    QuarkusTransaction.requiringNew()
        .run(() -> {
          Panache.getEntityManager()
              .createNativeQuery(
                  "insert into user_session (id, user_id, token_hash, last_seen_at, expires_at)"
                      + " values (?1, ?2, ?3, ?4, ?5) on conflict (token_hash) do nothing")
              .setParameter(1, UUID.randomUUID())
              .setParameter(2, userId)
              .setParameter(3, Secrets.sha256(token))
              .setParameter(4, OffsetDateTime.now(ZoneOffset.UTC))
              .setParameter(5, OffsetDateTime.now(ZoneOffset.UTC).plusDays(30))
              .executeUpdate();
        });
  }
}
