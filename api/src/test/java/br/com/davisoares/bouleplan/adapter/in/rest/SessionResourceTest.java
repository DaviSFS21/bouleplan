package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.TestClock;
import br.com.davisoares.bouleplan.TestUsers;
import br.com.davisoares.bouleplan.TestUsers.TestUser;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings({
  "PMD.TooManyMethods",
  "PMD.AvoidDuplicateLiterals",
  "PMD.TooManyStaticImports",
  "PMD.DoNotUseThreads",
  "PMD.AvoidInstantiatingObjectsInLoops"
}) // one test per rule; the race test starts threads
@QuarkusTest
@Anonymous
class SessionResourceTest {

  private static final String ME_PATH = "/auth/me";
  private static final String ACCOUNT = "/account";

  private static TestUser user() {
    return TestUsers.create("Pessoa", AuthApi.freshEmail());
  }

  @Test
  @DisplayName("GET /auth/me returns the account of the session")
  void me() {
    TestUser user = user();

    given()
        .spec(user.spec())
        .get(ME_PATH)
        .then()
        .statusCode(200)
        .body("id", equalTo(user.id().toString()))
        .body("name", equalTo("Pessoa"))
        .body("email", equalTo(user.email()))
        .body("$", not(hasKey("emailVerifiedAt")));
  }

  @Test
  @DisplayName("a request without a session, or with an unknown one, is 401 auth.required")
  void unauthenticated() {
    given()
        .get(ME_PATH)
        .then()
        .statusCode(401)
        .contentType("application/problem+json")
        .body("code", equalTo("auth.required"))
        .body("status", equalTo(401))
        .body("type", equalTo("/problems/auth"));
    given().cookie(TestUsers.SESSION_COOKIE, "unknown").get(ME_PATH).then().statusCode(401);
    given().cookie(TestUsers.SESSION_COOKIE, "").get(ME_PATH).then().statusCode(401);
  }

  @Test
  @DisplayName("the session lasts 30 days from the last renewal")
  void expires() {
    TestUser user = user();
    TestClock.pin(Instant.now().plus(Duration.ofDays(31)));

    given().spec(user.spec()).get(ME_PATH).then().statusCode(401);
  }

  @Test
  @DisplayName("the session slides forward at most once an hour, and the cookie is refreshed")
  void slides() {
    TestUser user = user();
    TestClock.pin(Instant.now().plus(Duration.ofMinutes(30)));
    assertThat(given().spec(user.spec()).get(ME_PATH).getHeader("Set-Cookie")).isNull();

    TestClock.pin(Instant.now().plus(Duration.ofHours(2)));
    Response renewed = given().spec(user.spec()).get(ME_PATH);

    assertThat(renewed.getHeader("Set-Cookie"))
        .startsWith("__Host-bp_session=" + user.token())
        .contains("HttpOnly", "Secure", "SameSite=Lax", "Max-Age=2592000");
    TestClock.pin(Instant.now().plus(Duration.ofHours(2)).plus(Duration.ofDays(29)));
    given().spec(user.spec()).get(ME_PATH).then().statusCode(200);
  }

  @Test
  @DisplayName("sign-out revokes this session only and clears the cookie")
  void signOut() {
    TestUser user = user();
    String other = TestUsers.openSession(user.id());

    Response response = given().spec(user.spec()).post("/auth/sign-out");

    response.then().statusCode(204);
    assertThat(response.getHeader("Set-Cookie"))
        .startsWith("__Host-bp_session=;")
        .contains("Max-Age=0");
    given().spec(user.spec()).get(ME_PATH).then().statusCode(401);
    given().spec(TestUsers.specFor(other)).get(ME_PATH).then().statusCode(200);
  }

  @Test
  @DisplayName("sign-out everywhere revokes every session of the account")
  void signOutEverywhere() {
    TestUser user = user();
    String other = TestUsers.openSession(user.id());
    TestUser bystander = user();

    given().spec(user.spec()).post("/auth/sign-out-everywhere").then().statusCode(204);

    given().spec(user.spec()).get(ME_PATH).then().statusCode(401);
    given().spec(TestUsers.specFor(other)).get(ME_PATH).then().statusCode(401);
    given().spec(bystander.spec()).get(ME_PATH).then().statusCode(200);
  }

  @Test
  @DisplayName("PATCH /account trims and saves the name")
  void rename() {
    TestUser user = user();

    given()
        .spec(user.spec())
        .contentType("application/merge-patch+json")
        .body("{\"name\": \"  Nova Pessoa  \"}")
        .patch(ACCOUNT)
        .then()
        .statusCode(200)
        .body("name", equalTo("Nova Pessoa"));
    given().spec(user.spec()).get(ME_PATH).then().body("name", equalTo("Nova Pessoa"));
  }

  @Test
  @DisplayName("PATCH /account rejects a blank, a too long and a malformed name")
  void renameRejects() {
    TestUser user = user();

    patch(user, "{\"name\": \"   \"}")
        .then()
        .statusCode(400)
        .body("code", equalTo("account.name.blank"));
    patch(user, "{\"name\": \"" + "a".repeat(121) + "\"}")
        .then()
        .statusCode(400)
        .body("code", equalTo("account.name.too-long"));
    patch(user, "{\"name\": \"" + "a".repeat(120) + "\"}").then().statusCode(200);
    patch(user, "{\"name\": \"a\\u0007b\"}")
        .then()
        .statusCode(400)
        .body("code", equalTo("account.name.invalid-characters"));
    patch(user, "{\"name\": null}").then().statusCode(400).body("code", equalTo("http.400"));
    patch(user, "{}").then().statusCode(400);
    patch(user, "{\"name\": \"Ok\", \"email\": \"x@y.test\"}").then().statusCode(400);
    patch(user, "{\"name\": 3}").then().statusCode(400);
  }

  private static Response patch(TestUser user, String body) {
    return given().spec(user.spec()).contentType(ContentType.JSON).body(body).patch(ACCOUNT);
  }

  @Test
  @DisplayName("DELETE /account deactivates it at once: 204, sessions revoked, deletion stamped")
  void deleteAccount() {
    TestUser user = user();
    String other = TestUsers.openSession(user.id());

    Response response = given().spec(user.spec()).delete(ACCOUNT);

    response.then().statusCode(204);
    assertThat(response.getHeader("Set-Cookie")).contains("Max-Age=0");
    assertThat(TestTokens.deletionRequested(user.id())).isTrue();
    given().spec(user.spec()).get(ME_PATH).then().statusCode(401);
    given().spec(TestUsers.specFor(other)).get(ME_PATH).then().statusCode(401);
  }

  @Test
  @DisplayName("unsafe requests need the web app's Origin")
  void originCheck() {
    TestUser user = user();
    String body = "{\"name\": \"Ok\"}";

    for (String origin :
        new String[] {null, "http://evil.test", "http://localhost:3001", "null", "::"}) {
      io.restassured.specification.RequestSpecification request =
          given().cookie(TestUsers.SESSION_COOKIE, user.token()).contentType(ContentType.JSON);
      if (origin != null) {
        request = request.header("Origin", origin);
      }
      request
          .body(body)
          .patch(ACCOUNT)
          .then()
          .statusCode(403)
          .contentType("application/problem+json")
          .body("code", equalTo("auth.origin"));
    }
    given()
        .cookie(TestUsers.SESSION_COOKIE, user.token())
        .header("Origin", "HTTP://LOCALHOST:3000")
        .contentType(ContentType.JSON)
        .body(body)
        .patch(ACCOUNT)
        .then()
        .statusCode(200);
    given().cookie(TestUsers.SESSION_COOKIE, user.token()).get(ME_PATH).then().statusCode(200);
    given().cookie(TestUsers.SESSION_COOKIE, user.token()).delete(ACCOUNT).then().statusCode(403);
  }

  @Test
  @DisplayName("a rename racing a deletion never writes the deletion away")
  void renameCannotUndoDeletion() throws Exception {
    for (int round = 0; round < 5; round++) {
      TestUser user = user();
      ExecutorService pool = Executors.newFixedThreadPool(2);
      CountDownLatch go = new CountDownLatch(1);
      try {
        Future<Integer> rename =
            pool.submit(() -> {
              go.await();
              return patch(user, "{\"name\": \"Renamed\"}").statusCode();
            });
        Future<Integer> delete =
            pool.submit(() -> {
              go.await();
              return given().spec(user.spec()).delete(ACCOUNT).statusCode();
            });
        go.countDown();

        assertThat(rename.get()).isIn(200, 401);
        assertThat(delete.get()).isEqualTo(204);
      } finally {
        pool.shutdownNow();
      }
      assertThat(TestTokens.deletionRequested(user.id())).isTrue();
    }
  }
}
