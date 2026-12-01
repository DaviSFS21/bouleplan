package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.TestUsers;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Walks the OpenAPI document, so an endpoint added without a session check fails here. */
@QuarkusTest
@Anonymous
class AuthProtectionTest {

  private static final Set<String> PUBLIC =
      Set.of(
          "GET /auth/config",
          "POST /auth/email/start",
          "POST /auth/email/verify",
          "GET /auth/google/start",
          "GET /auth/google/callback");

  /** Every operation the API documents, as {@code METHOD /path/{param}}. */
  static List<String> operations() {
    String json =
        given()
            .spec(TestUsers.create("Reader", AuthApi.freshEmail()).spec())
            .queryParam("format", "json")
            .get("/q/openapi")
            .then()
            .statusCode(200)
            .extract()
            .asString();
    Map<String, Map<String, Object>> paths = JsonPath.from(json).getMap("paths");
    List<String> operations = new ArrayList<>();
    paths.forEach((path, methods) ->
        methods.keySet().stream()
            .filter(method -> !"parameters".equals(method))
            .forEach(
                method -> operations.add(method.toUpperCase(java.util.Locale.ROOT) + " " + path)));
    return operations;
  }

  @Test
  @DisplayName("every documented endpoint but the sign-in ones answers 401 without a session")
  void everythingElseIsProtected() {
    List<String> operations = operations();

    assertThat(operations).hasSizeGreaterThan(40).containsAll(PUBLIC);
    for (String operation : operations) {
      if (PUBLIC.contains(operation)) {
        continue;
      }
      String[] parts = operation.split(" ", 2);
      String path =
          parts[1]
              .replaceAll("\\{[^}]*Id}|\\{id}", UUID.randomUUID().toString())
              .replaceAll("\\{[^}]+}", "2026-11-16");
      given()
          .header("Origin", TestUsers.ORIGIN)
          .contentType(ContentType.JSON)
          .body("{}")
          .request(parts[0], path)
          .then()
          .statusCode(401)
          .body("code", equalTo("auth.required"));
    }
  }

  @Test
  @DisplayName("the health checks and the sign-in endpoints are reachable without a session")
  void publicEndpoints() {
    given().get("/q/health/ready").then().statusCode(200);
    given().get("/q/health").then().statusCode(200);
    given().get("/auth/config").then().statusCode(200);
    given()
        .header("Origin", TestUsers.ORIGIN)
        .contentType(ContentType.JSON)
        .body("{}")
        .post("/auth/email/start")
        .then()
        .statusCode(400);
  }

  @Test
  @DisplayName("an unknown path is 401 too, so routes are not probed without a session")
  void unknownPath() {
    given().get("/nothing-here").then().statusCode(401);
  }
}
