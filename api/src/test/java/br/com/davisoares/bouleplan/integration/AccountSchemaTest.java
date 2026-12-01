package br.com.davisoares.bouleplan.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.davisoares.bouleplan.TestUsers;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings("PMD.AvoidDuplicateLiterals") // inline values keep each case readable
@QuarkusTest
class AccountSchemaTest {

  private static final String SESSION_INSERT =
      "insert into user_session (id, user_id, token_hash, expires_at)"
          + " values (?1, ?2, ?3, now() + interval '1 day')";
  private static final String TOKEN_INSERT =
      "insert into login_token (id, email, token_hash, code_hash, expires_at)"
          + " values (?1, ?2, ?3, ?4, now() + interval '15 minutes')";
  private static final String IDENTITY_INSERT =
      "insert into user_identity (id, user_id, provider, subject) values (?1, ?2, ?3, ?4)";

  @Inject EntityManager entityManager;

  private void run(String sql, Object... parameters) {
    QuarkusTransaction.requiringNew()
        .run(() -> {
          jakarta.persistence.Query query = entityManager.createNativeQuery(sql);
          for (int i = 0; i < parameters.length; i++) {
            query.setParameter(i + 1, parameters[i]);
          }
          query.executeUpdate();
        });
  }

  private UUID user() {
    return TestUsers.create("Schema", "schema-" + UUID.randomUUID() + "@example.test").id();
  }

  private static byte[] bytes() {
    return UUID.randomUUID().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("the seeded user gets the owner's email from the Flyway placeholder")
  void seededOwner() {
    Object email =
        QuarkusTransaction.requiringNew()
            .call(() ->
                entityManager
                    .createNativeQuery("select email from app_user where id = ?1")
                    .setParameter(1, TestUsers.OWNER_ID)
                    .getSingleResult());

    assertThat(email).isEqualTo(TestUsers.OWNER_EMAIL);
  }

  @Test
  @DisplayName("an account needs a normalized, unique email")
  void userEmail() {
    assertThatThrownBy(
            () -> run("insert into app_user (id, name) values (?1, 'X')", UUID.randomUUID()))
        .isInstanceOf(PersistenceException.class);
    String email = "unique-" + UUID.randomUUID() + "@example.test";
    run("insert into app_user (id, name, email) values (?1, 'X', ?2)", UUID.randomUUID(), email);

    assertThatThrownBy(() ->
            run(
                "insert into app_user (id, name, email) values (?1, 'X', ?2)",
                UUID.randomUUID(),
                email))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("app_user_email_key");
    for (String bad : new String[] {"Upper@example.test", " padded@example.test", ""}) {
      assertThatThrownBy(() ->
              run(
                  "insert into app_user (id, name, email) values (?1, 'X', ?2)",
                  UUID.randomUUID(),
                  bad))
          .isInstanceOf(PersistenceException.class)
          .hasMessageContaining("app_user_email_normalized");
    }
  }

  @Test
  @DisplayName("an account can hold verification, terms and deletion stamps")
  void userStamps() {
    assertThatCode(() ->
            run(
                "insert into app_user (id, name, email, email_verified_at, terms_accepted_at,"
                    + " terms_version,"
                    + " deletion_requested_at) values (?1, 'X', ?2, now(), now(), 'v1', now())",
                UUID.randomUUID(),
                "stamps-" + UUID.randomUUID() + "@example.test"))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("a session needs a user, a unique token hash and an expiry")
  void session() {
    UUID user = user();
    byte[] hash = bytes();
    run(SESSION_INSERT, UUID.randomUUID(), user, hash);

    assertThatThrownBy(() -> run(SESSION_INSERT, UUID.randomUUID(), user, hash))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("user_session_token_hash_key");
    assertThatThrownBy(() -> run(SESSION_INSERT, UUID.randomUUID(), UUID.randomUUID(), bytes()))
        .isInstanceOf(PersistenceException.class);
    assertThatThrownBy(() ->
            run(
                "insert into user_session (id, user_id, token_hash) values (?1, ?2, ?3)",
                UUID.randomUUID(),
                user,
                bytes()))
        .isInstanceOf(PersistenceException.class);
    assertThatThrownBy(() ->
            run(
                "insert into user_session (id, user_id, expires_at) values (?1, ?2, now())",
                UUID.randomUUID(),
                user))
        .isInstanceOf(PersistenceException.class);
  }

  @Test
  @DisplayName("a login token has a unique hash, a normalized email and non-negative attempts")
  void loginToken() {
    byte[] hash = bytes();
    String email = "token-" + UUID.randomUUID() + "@example.test";
    run(TOKEN_INSERT, UUID.randomUUID(), email, hash, bytes());

    assertThatThrownBy(() -> run(TOKEN_INSERT, UUID.randomUUID(), email, hash, bytes()))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("login_token_token_hash_key");
    assertThatThrownBy(
            () -> run(TOKEN_INSERT, UUID.randomUUID(), "Upper@example.test", bytes(), bytes()))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("login_token_email_normalized");
    assertThatThrownBy(() ->
            run(
                "insert into login_token (id, email, token_hash, code_hash, expires_at, attempts)"
                    + " values (?1, ?2, ?3, ?4, now(), -1)",
                UUID.randomUUID(),
                email,
                bytes(),
                bytes()))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("login_token_attempts_not_negative");
    assertThatThrownBy(() ->
            run(
                "insert into login_token (id, email, token_hash, expires_at)"
                    + " values (?1, ?2, ?3, now())",
                UUID.randomUUID(),
                email,
                bytes()))
        .isInstanceOf(PersistenceException.class);
    assertThatThrownBy(() ->
            run(
                "insert into login_token (id, email, token_hash, code_hash)"
                    + " values (?1, ?2, ?3, ?4)",
                UUID.randomUUID(),
                email,
                bytes(),
                bytes()))
        .isInstanceOf(PersistenceException.class);
  }

  @Test
  @DisplayName("an identity needs a user, the google provider and a unique subject")
  void identity() {
    UUID user = user();
    String subject = "sub-" + UUID.randomUUID();
    run(IDENTITY_INSERT, UUID.randomUUID(), user, "google", subject);

    assertThatThrownBy(() -> run(IDENTITY_INSERT, UUID.randomUUID(), user(), "google", subject))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("user_identity_provider_subject_key");
    assertThatThrownBy(() -> run(IDENTITY_INSERT, UUID.randomUUID(), user, "github", "other"))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("user_identity_provider_valid");
    assertThatThrownBy(() -> run(IDENTITY_INSERT, UUID.randomUUID(), user, "google", "  "))
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("user_identity_subject_not_blank");
    assertThatThrownBy(
            () -> run(IDENTITY_INSERT, UUID.randomUUID(), UUID.randomUUID(), "google", "x"))
        .isInstanceOf(PersistenceException.class);
  }
}
