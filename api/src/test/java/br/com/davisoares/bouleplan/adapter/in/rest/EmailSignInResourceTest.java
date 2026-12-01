package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.TestClock;
import br.com.davisoares.bouleplan.TestUsers;
import io.quarkus.mailer.MockMailbox;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings({
  "PMD.TooManyMethods",
  "PMD.AvoidDuplicateLiterals"
}) // one test per rule of the sign-in
@QuarkusTest
@Anonymous
class EmailSignInResourceTest {

  private static final String INVITED = "invited@example.test";

  @Inject MockMailbox mailbox;

  @BeforeEach
  void clearMailbox() {
    mailbox.clear();
  }

  @Test
  @DisplayName("start answers the same 202 for a known, an invited and an unknown address")
  void neutralAnswer() {
    String known = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String unknown = AuthApi.freshEmail();

    String knownBody =
        AuthApi.start(known, AuthApi.freshAddress()).then().statusCode(202).extract().asString();
    String invitedBody =
        AuthApi.start("Invited@Example.test", AuthApi.freshAddress())
            .then()
            .statusCode(202)
            .extract()
            .asString();
    String unknownBody =
        AuthApi.start(unknown, AuthApi.freshAddress()).then().statusCode(202).extract().asString();

    assertThat(knownBody).isEqualTo(invitedBody).isEqualTo(unknownBody);
    AuthApi.awaitMail(mailbox, known, 1);
    AuthApi.awaitMail(mailbox, INVITED, 1);
    assertThat(mailbox.getMailsSentTo(unknown)).isEmpty();
  }

  @Test
  @DisplayName("the email is pt-BR, has a link and a code, and an HTML part")
  void emailContent() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    AuthApi.start(email, AuthApi.freshAddress()).then().statusCode(202);

    AuthApi.awaitMail(mailbox, email, 1);

    io.quarkus.mailer.Mail mail = mailbox.getMailsSentTo(email).get(0);
    assertThat(mail.getSubject()).isEqualTo("Seu acesso ao Bouléplan");
    assertThat(mail.getText()).contains("http://localhost:3000/entrar/confirmar?token=");
    assertThat(mail.getHtml()).contains("<a href=\"http://localhost:3000/entrar/confirmar?token=");
  }

  @Test
  @DisplayName("an invited address signs in by link, creates the account and sets a safe cookie")
  void signInByLinkCreatesAccount() {
    String email = INVITED;
    String address = AuthApi.freshAddress();
    AuthApi.start(email, address).then().statusCode(202);
    AuthApi.Sent sent = AuthApi.awaitMail(mailbox, email, 1);

    Response response = AuthApi.verifyToken(sent.token(), address);

    response
        .then()
        .statusCode(200)
        .body("user.email", equalTo(email))
        .body("user.name", equalTo("invited"))
        .body("isNew", equalTo(true));
    String cookie = response.getHeader("Set-Cookie");
    assertThat(cookie)
        .startsWith("__Host-bp_session=")
        .contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/", "Max-Age=2592000")
        .doesNotContain("Domain");
    given()
        .cookie(AuthApi.SESSION_COOKIE, response.getCookie(AuthApi.SESSION_COOKIE))
        .get("/auth/me")
        .then()
        .statusCode(200)
        .body("email", equalTo(email));
  }

  @Test
  @DisplayName("a known address signs in with the code, and the account is not new")
  void signInByCode() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String address = AuthApi.freshAddress();
    AuthApi.start(email.toUpperCase(java.util.Locale.ROOT), address).then().statusCode(202);
    AuthApi.Sent sent = AuthApi.awaitMail(mailbox, email, 1);

    AuthApi.verifyCode(email, sent.code(), address)
        .then()
        .statusCode(200)
        .body("user.name", equalTo("Known"))
        .body("isNew", equalTo(false));
  }

  @Test
  @DisplayName("a token works once")
  void tokenIsSingleUse() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String address = AuthApi.freshAddress();
    AuthApi.start(email, address);
    AuthApi.Sent sent = AuthApi.awaitMail(mailbox, email, 1);
    AuthApi.verifyToken(sent.token(), address).then().statusCode(200);

    AuthApi.verifyToken(sent.token(), address)
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_INVALID));
    AuthApi.verifyCode(email, sent.code(), address)
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_INVALID));
  }

  @Test
  @DisplayName("a new email voids the previous token and code")
  void newEmailVoidsThePrevious() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String address = AuthApi.freshAddress();
    AuthApi.start(email, address);
    AuthApi.Sent first = AuthApi.awaitMail(mailbox, email, 1);
    AuthApi.start(email, address);
    AuthApi.Sent second = AuthApi.awaitMail(mailbox, email, 2);

    AuthApi.verifyToken(first.token(), address).then().statusCode(400);
    AuthApi.verifyToken(second.token(), address).then().statusCode(200);
  }

  @Test
  @DisplayName("a token or code is expired after 15 minutes")
  void expires() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String address = AuthApi.freshAddress();
    AuthApi.start(email, address);
    AuthApi.Sent sent = AuthApi.awaitMail(mailbox, email, 1);
    TestClock.pin(Instant.now().plus(Duration.ofMinutes(16)));

    AuthApi.verifyToken(sent.token(), address)
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_EXPIRED));
    AuthApi.verifyCode(email, sent.code(), address)
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_EXPIRED));
  }

  @Test
  @DisplayName("five wrong codes lock the token, even for the right code")
  void fiveAttempts() {
    String email = TestUsers.create("Known", AuthApi.freshEmail()).email();
    String address = AuthApi.freshAddress();
    AuthApi.start(email, address);
    AuthApi.Sent sent = AuthApi.awaitMail(mailbox, email, 1);
    String wrong = "000000".equals(sent.code()) ? "111111" : "000000";

    for (int i = 0; i < 5; i++) {
      AuthApi.verifyCode(email, wrong, address).then().statusCode(400);
    }

    AuthApi.verifyCode(email, sent.code(), address)
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_INVALID));
    AuthApi.verifyToken(sent.token(), address).then().statusCode(400);
  }

  @Test
  @DisplayName("a code for an address that never started is invalid")
  void noToken() {
    AuthApi.verifyCode(AuthApi.freshEmail(), "123456", AuthApi.freshAddress())
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_INVALID));
    AuthApi.verifyToken("not-a-token", AuthApi.freshAddress())
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_INVALID));
  }

  @Test
  @DisplayName("sending a sixth email to one address in 15 minutes is rate limited")
  void emailRateLimit() {
    String email = AuthApi.freshEmail();
    for (int i = 0; i < 5; i++) {
      AuthApi.start(email, AuthApi.freshAddress()).then().statusCode(202);
    }

    AuthApi.start(email, AuthApi.freshAddress())
        .then()
        .statusCode(429)
        .body("code", equalTo(AuthApi.RATE_LIMITED));
  }

  @Test
  @DisplayName("the twenty-first start from one address in an hour is rate limited")
  void addressRateLimit() {
    String address = AuthApi.freshAddress();
    for (int i = 0; i < 20; i++) {
      AuthApi.start(AuthApi.freshEmail(), address).then().statusCode(202);
    }

    AuthApi.start(AuthApi.freshEmail(), address).then().statusCode(429);
  }

  @Test
  @DisplayName("the eleventh verification from one address is rate limited")
  void verifyRateLimit() {
    String address = AuthApi.freshAddress();
    for (int i = 0; i < 10; i++) {
      AuthApi.verifyToken("nope", address).then().statusCode(400);
    }

    AuthApi.verifyToken("nope", address)
        .then()
        .statusCode(429)
        .body("code", equalTo(AuthApi.RATE_LIMITED));
  }

  @Test
  @DisplayName("a forged left part of X-Forwarded-For does not escape the address limit")
  void forwardedForCannotBeForged() {
    String address = AuthApi.freshAddress();
    for (int i = 0; i < 20; i++) {
      AuthApi.start(AuthApi.freshEmail(), "198.51.100." + i + ", " + address)
          .then()
          .statusCode(202);
    }

    AuthApi.start(AuthApi.freshEmail(), "203.0.113.7, " + address).then().statusCode(429);
  }

  @Test
  @DisplayName("an uninvited address cannot sign in even with a valid code row")
  void uninvitedCannotEnter() {
    String email = AuthApi.freshEmail();
    AuthApi.start(email, AuthApi.freshAddress()).then().statusCode(202);
    String address = AuthApi.freshAddress();
    String code = "424242";
    TestTokens.insert(email, "known-token-" + email, code);

    AuthApi.verifyCode(email, code, address)
        .then()
        .statusCode(400)
        .body("code", equalTo(AuthApi.CODE_INVALID));
    AuthApi.verifyToken("known-token-" + email, address).then().statusCode(400);
  }

  @Test
  @DisplayName("start and verify bodies are strict")
  void strictBodies() {
    String address = AuthApi.freshAddress();

    AuthApi.post(AuthApi.START_PATH, "{}", address)
        .then()
        .statusCode(400)
        .body("code", equalTo("http.400"));
    AuthApi.post(AuthApi.START_PATH, "{\"email\": null}", address).then().statusCode(400);
    AuthApi.post(AuthApi.START_PATH, "{\"email\": 1}", address).then().statusCode(400);
    AuthApi.post(AuthApi.START_PATH, "{\"email\": \"a@b.test\", \"x\": 1}", address)
        .then()
        .statusCode(400);
    AuthApi.post(AuthApi.START_PATH, "{\"email\": \"not-an-email\"}", address)
        .then()
        .statusCode(400)
        .body("code", equalTo("auth.email.invalid"));
    AuthApi.post(AuthApi.VERIFY_PATH, "{}", address).then().statusCode(400);
    AuthApi.post(AuthApi.VERIFY_PATH, "{\"token\": \"a\", \"email\": \"a@b.test\"}", address)
        .then()
        .statusCode(400);
    AuthApi.post(AuthApi.VERIFY_PATH, "{\"email\": \"a@b.test\"}", address).then().statusCode(400);
    given()
        .header("Origin", TestUsers.ORIGIN)
        .contentType(ContentType.JSON)
        .post(AuthApi.VERIFY_PATH)
        .then()
        .statusCode(400);
  }

  @Test
  @DisplayName("signing in again cancels a pending deletion")
  void signInCancelsDeletion() {
    TestUsers.TestUser user = TestUsers.create("Leaving", AuthApi.freshEmail());
    given().spec(user.spec()).delete("/account").then().statusCode(204);
    given().spec(user.spec()).get("/auth/me").then().statusCode(401);

    AuthApi.signedInAs(user.email(), mailbox).then().statusCode(200);

    assertThat(TestTokens.deletionRequested(user.id())).isFalse();
  }
}
