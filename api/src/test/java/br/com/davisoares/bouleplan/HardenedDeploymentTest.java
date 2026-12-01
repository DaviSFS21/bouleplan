package br.com.davisoares.bouleplan;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The settings as Docker Compose passes them when a variable is unset (empty), with the internal
 * routes closed as in production.
 */
@QuarkusTest
@Anonymous
@TestProfile(HardenedDeploymentTest.EmptySettings.class)
class HardenedDeploymentTest {

  /** Every optional setting empty, and the /q routes denied. */
  @SuppressWarnings("PMD.PublicMemberInNonPublicType") // Quarkus builds the profile by reflection
  public static class EmptySettings implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.ofEntries(
          Map.entry("bouleplan.google.client-id", ""),
          Map.entry("bouleplan.google.client-secret", ""),
          Map.entry("bouleplan.google.redirect-uri", ""),
          Map.entry("bouleplan.google.issuer", ""),
          Map.entry("bouleplan.google.authorization-endpoint", ""),
          Map.entry("bouleplan.google.token-endpoint", ""),
          Map.entry("bouleplan.google.jwks-uri", ""),
          Map.entry("bouleplan.auth.invited-emails", ""),
          Map.entry("bouleplan.proxy.trusted-addresses", ""),
          Map.entry("quarkus.mailer.username", ""),
          Map.entry("quarkus.mailer.password", ""),
          Map.entry("quarkus.http.auth.permission.internal.policy", "deny"));
    }
  }

  @Test
  @DisplayName("the API boots with every optional setting empty, and Google is off")
  void bootsWithEmptySettings() {
    given().get("/auth/config").then().statusCode(200).body("googleEnabled", equalTo(false));
    given().get("/auth/google/start").then().statusCode(404);
    given().get("/auth/google/callback").then().statusCode(404);
  }

  @Test
  @DisplayName("only the health checks are reachable under /q, even with a session")
  void internalRoutesAreClosed() {
    given().spec(TestUsers.specFor("unused")).get("/q/health/ready").then().statusCode(200);
    given().spec(TestUsers.specFor(ownerToken())).get("/q/openapi").then().statusCode(403);
    given().get("/q/openapi").then().statusCode(401);
  }

  @Test
  @DisplayName("production denies /q by default; only the test profile opens it")
  void shippedConfigurationDeniesInternalRoutes() throws IOException {
    Properties properties = new Properties();
    try (InputStream in = getClass().getResourceAsStream("/application.properties")) {
      properties.load(in);
    }

    assertThat(properties)
        .containsEntry("quarkus.http.auth.permission.internal.paths", "/q/*")
        .containsEntry("quarkus.http.auth.permission.internal.policy", "deny");
  }

  private static String ownerToken() {
    return TestUsers.openSession(TestUsers.OWNER_ID);
  }
}
