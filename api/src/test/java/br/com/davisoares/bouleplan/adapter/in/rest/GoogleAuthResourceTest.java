package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.TestUsers;
import br.com.davisoares.bouleplan.domain.Secrets;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.lang.JoseException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@SuppressWarnings({
  "PMD.TooManyMethods",
  "PMD.AvoidDuplicateLiterals"
}) // one test per step and failure of the flow
@QuarkusTest
@Anonymous
class GoogleAuthResourceTest {

  private static final String CALLBACK_PATH = "/auth/google/callback";
  private static final String HOME = "http://localhost:3000/";

  private static GoogleStub stub;

  /** One round trip to Google's authorization endpoint, as the browser would see it. */
  private record Flow(String state, String nonce, String oauthCookie, Map<String, String> query) {}

  @BeforeAll
  static void startStub() throws Exception {
    stub = new GoogleStub();
  }

  @AfterAll
  static void stopStub() {
    stub.close();
  }

  private static Flow begin() {
    Response response = given().redirects().follow(false).get("/auth/google/start");
    response.then().statusCode(302);
    URI location = URI.create(response.getHeader("Location"));
    Map<String, String> query =
        Arrays.stream(location.getRawQuery().split("&"))
            .map(pair -> pair.split("=", 2))
            .collect(
                Collectors.toMap(
                    pair -> pair[0],
                    pair -> java.net.URLDecoder.decode(pair[1], StandardCharsets.UTF_8),
                    (a, b) -> b));
    assertThat(location.toString()).startsWith(GoogleStub.ISSUER + "/authorize?");
    return new Flow(
        query.get("state"), query.get("nonce"), response.getCookie("__Host-bp_oauth"), query);
  }

  private static Response callback(Flow flow, String code) {
    return given()
        .redirects()
        .follow(false)
        .cookie("__Host-bp_oauth", flow.oauthCookie())
        .queryParam("code", code)
        .queryParam("state", flow.state())
        .get(CALLBACK_PATH);
  }

  private static String newCode() {
    return "code-" + UUID.randomUUID();
  }

  @Test
  @DisplayName("GET /auth/config says Google is enabled when it is configured")
  void config() {
    given().get("/auth/config").then().statusCode(200).body("googleEnabled", equalTo(true));
  }

  @Test
  @DisplayName(
      "start redirects to Google with code flow, PKCE, state and nonce, and sets the cookie")
  void startRedirects() {
    Response response = given().redirects().follow(false).get("/auth/google/start");

    Flow flow = begin();
    assertThat(flow.query())
        .containsEntry("response_type", "code")
        .containsEntry("client_id", GoogleStub.CLIENT_ID)
        .containsEntry("code_challenge_method", "S256")
        .containsEntry("redirect_uri", "http://localhost:3000/api/auth/google/callback")
        .containsKeys("state", "nonce", "code_challenge");
    assertThat(response.getHeader("Set-Cookie"))
        .startsWith("__Host-bp_oauth=")
        .contains("HttpOnly", "Secure", "SameSite=Lax", "Path=/", "Max-Age=600");
  }

  @Test
  @DisplayName("a new invited Google account signs in, with its name from the token")
  void createsInvitedAccount() throws JoseException {
    Flow flow = begin();
    String code = newCode();
    stub.issue(code, "sub-" + UUID.randomUUID(), "google-new@example.test", flow.nonce());

    Response response = callback(flow, code);

    response.then().statusCode(302).header("Location", equalTo(HOME));
    assertThat(response.getHeaders().getValues("Set-Cookie"))
        .anyMatch(cookie -> cookie.startsWith("__Host-bp_session="));
    given()
        .cookie(TestUsers.SESSION_COOKIE, response.getCookie(TestUsers.SESSION_COOKIE))
        .get("/auth/me")
        .then()
        .statusCode(200)
        .body("name", equalTo("Pessoa Google"))
        .body("email", equalTo("google-new@example.test"));
  }

  @Test
  @DisplayName("PKCE: the verifier sent to Google hashes to the challenge in the redirect")
  void pkceVerifierMatchesChallenge() throws JoseException {
    Flow flow = begin();
    String code = newCode();
    stub.issue(code, "sub-" + UUID.randomUUID(), TestUsers.OWNER_EMAIL, flow.nonce());

    callback(flow, code).then().statusCode(302);

    String verifier = stub.lastTokenRequest().get("code_verifier");
    String challenge =
        Base64.getUrlEncoder().withoutPadding().encodeToString(Secrets.sha256(verifier));
    assertThat(challenge).isEqualTo(flow.query().get("code_challenge"));
  }

  @Test
  @DisplayName("an existing account with the same verified email gets the identity linked")
  void linksByVerifiedEmail() throws JoseException {
    TestUsers.TestUser user = TestUsers.create("Existing", AuthApi.freshEmail());
    String subject = "sub-" + UUID.randomUUID();
    Flow first = begin();
    String code = newCode();
    stub.issue(code, subject, user.email(), first.nonce());
    callback(first, code).then().statusCode(302).header("Location", equalTo(HOME));

    Flow second = begin();
    String again = newCode();
    stub.issue(again, subject, "changed-" + user.email(), second.nonce());
    Response response = callback(second, again);

    response.then().statusCode(302).header("Location", equalTo(HOME));
    given()
        .cookie(TestUsers.SESSION_COOKIE, response.getCookie(TestUsers.SESSION_COOKIE))
        .get("/auth/me")
        .then()
        .body("id", equalTo(user.id().toString()));
  }

  @Test
  @DisplayName("an email that is not invited is sent back with erro=convite")
  void notInvited() throws JoseException {
    Flow flow = begin();
    String code = newCode();
    stub.issue(code, "sub-" + UUID.randomUUID(), AuthApi.freshEmail(), flow.nonce());

    callback(flow, code)
        .then()
        .statusCode(302)
        .header("Location", equalTo("http://localhost:3000/entrar?erro=convite"));
  }

  private static void assertRejected(String subject, Consumer<JwtClaims> tweak)
      throws JoseException {
    Flow flow = begin();
    String code = newCode();
    stub.issue(code, subject, "google-new@example.test", flow.nonce(), tweak);

    callback(flow, code)
        .then()
        .statusCode(302)
        .header("Location", equalTo("http://localhost:3000/entrar?erro=google"));
  }

  @Test
  @DisplayName("tokens that fail verification are sent back with erro=google")
  void badTokens() throws JoseException {
    assertRejected("s1", claims -> claims.setClaim("nonce", "another-nonce"));
    assertRejected("s2", claims -> claims.setExpirationTimeMinutesInTheFuture(-10));
    assertRejected("s3", claims -> claims.setAudience("other"));
    assertRejected("s4", claims -> claims.setIssuer("https://evil.test"));
    assertRejected("s6", claims -> claims.setClaim("email_verified", false));
    assertRejected("s7", claims -> claims.unsetClaim("sub"));
    assertRejected("s8", claims -> claims.setClaim("email_verified", "true"));
  }

  @Test
  @DisplayName("a token signed with another key than the published one is refused")
  void forgedToken() throws JoseException {
    Flow forged = begin();
    String code = newCode();
    stub.issueForged(code, "s5", "google-new@example.test", forged.nonce());

    callback(forged, code)
        .then()
        .statusCode(302)
        .header("Location", equalTo("http://localhost:3000/entrar?erro=google"));
  }

  @Test
  @DisplayName("a callback with a wrong state, no cookie, an error or an unknown code fails safely")
  void badCallbacks() {
    Flow flow = begin();
    String google = "http://localhost:3000/entrar?erro=google";

    given()
        .redirects()
        .follow(false)
        .cookie("__Host-bp_oauth", flow.oauthCookie())
        .queryParam("code", "x")
        .queryParam("state", "other")
        .get(CALLBACK_PATH)
        .then()
        .statusCode(302)
        .header("Location", equalTo(google));
    given()
        .redirects()
        .follow(false)
        .queryParam("code", "x")
        .queryParam("state", flow.state())
        .get(CALLBACK_PATH)
        .then()
        .statusCode(302)
        .header("Location", equalTo(google));
    given()
        .redirects()
        .follow(false)
        .cookie("__Host-bp_oauth", "garbage")
        .queryParam("code", "x")
        .queryParam("state", flow.state())
        .get(CALLBACK_PATH)
        .then()
        .statusCode(302)
        .header("Location", equalTo(google));
    given()
        .redirects()
        .follow(false)
        .queryParam("error", "access_denied")
        .get(CALLBACK_PATH)
        .then()
        .statusCode(302)
        .header("Location", equalTo(google));
    callback(flow, "unknown-code").then().statusCode(302).header("Location", equalTo(google));
    given()
        .redirects()
        .follow(false)
        .cookie("__Host-bp_oauth", flow.oauthCookie())
        .queryParam("state", flow.state())
        .get(CALLBACK_PATH)
        .then()
        .statusCode(302)
        .header("Location", equalTo(google));
  }

  @Test
  @DisplayName("the state cookie is bound to the browser: a stranger's state does not match")
  void stateBoundToBrowser() throws JoseException {
    Flow victim = begin();
    Flow attacker = begin();
    String code = newCode();
    stub.issue(code, "sub-x", "google-new@example.test", attacker.nonce());

    given()
        .redirects()
        .follow(false)
        .cookie("__Host-bp_oauth", victim.oauthCookie())
        .queryParam("code", code)
        .queryParam("state", attacker.state())
        .get(CALLBACK_PATH)
        .then()
        .header("Location", equalTo("http://localhost:3000/entrar?erro=google"));
  }
}
