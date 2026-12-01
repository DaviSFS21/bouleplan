package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import br.com.davisoares.bouleplan.Anonymous;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * No account can read or change another account's data. Every endpoint that takes an id of another
 * account's resource answers 404, never 403, so existence is not leaked.
 */
@QuarkusTest
@Anonymous
class DataIsolationTest {

  /** Endpoints that never take another account's id: they only ever see the caller's own rows. */
  private static final Set<String> SCOPED_TO_CALLER =
      Set.of(
          "GET /initiatives",
          "POST /initiatives",
          "GET /tasks",
          "GET /planner",
          "POST /calendar-events",
          "GET /introspections/{weekStart}",
          "PUT /introspections/{weekStart}",
          "POST /introspections/{weekStart}/close");

  /** One attempt by the intruder; {@code operation} is the OpenAPI spelling of the endpoint. */
  record Attempt(String operation, String path, String body) {

    @Override
    public String toString() {
      return operation + " as " + path;
    }

    String method() {
      return operation.split(" ")[0];
    }
  }

  private static Attempt of(String operation, String path) {
    return new Attempt(operation, path, "{}");
  }

  private static Attempt of(String operation, String path, String body) {
    return new Attempt(operation, path, body);
  }

  static List<Attempt> attempts() {
    return List.of(
        of("PATCH /initiatives/{id}", "/initiatives/{initiative}", "{\"name\": \"Hacked\"}"),
        of("GET /initiatives/{id}", "/initiatives/{initiative}"),
        of("DELETE /initiatives/{id}", "/initiatives/{initiative}"),
        of("POST /initiatives/{id}/archive", "/initiatives/{initiative}/archive"),
        of("POST /initiatives/{id}/unarchive", "/initiatives/{initiative}/unarchive"),
        of("POST /initiatives/{id}/restore", "/initiatives/{initiative}/restore"),
        of("GET /initiatives/{id}/epics", "/initiatives/{initiative}/epics"),
        of(
            "POST /initiatives/{id}/epics",
            "/initiatives/{initiative}/epics",
            "{\"name\": \"Planted\"}"),
        of(
            "POST /initiatives/{id}/tasks",
            "/initiatives/{initiative}/tasks",
            "{\"title\": \"Planted\"}"),
        of(
            "POST /initiatives/{id}/tasks",
            "/initiatives/{intruderInitiative}/tasks",
            "{\"title\": \"Planted\", \"epicId\": \"{epic}\"}"),
        of("POST /initiatives/{id}/unarchive", "/initiatives/{archivedInitiative}/unarchive"),
        of("POST /initiatives/{id}/restore", "/initiatives/{deletedInitiative}/restore"),
        of("POST /epics/{id}/unarchive", "/epics/{archivedEpic}/unarchive"),
        of("POST /epics/{id}/restore", "/epics/{deletedEpic}/restore"),
        of("POST /tasks/{id}/unarchive", "/tasks/{archivedTask}/unarchive"),
        of("POST /tasks/{id}/restore", "/tasks/{deletedTask}/restore"),
        of("PATCH /tasks/{id}", "/tasks/{intruderTask}", "{\"epicId\": \"{epic}\"}"),
        of("GET /epics/{id}", "/epics/{epic}"),
        of("PATCH /epics/{id}", "/epics/{epic}", "{\"name\": \"Hacked\"}"),
        of("DELETE /epics/{id}", "/epics/{epic}"),
        of("POST /epics/{id}/archive", "/epics/{epic}/archive"),
        of("POST /epics/{id}/unarchive", "/epics/{epic}/unarchive"),
        of("POST /epics/{id}/restore", "/epics/{epic}/restore"),
        of("GET /tasks/{id}", "/tasks/{task}"),
        of("PATCH /tasks/{id}", "/tasks/{task}", "{\"title\": \"Hacked\"}"),
        of("DELETE /tasks/{id}", "/tasks/{task}"),
        of("POST /tasks/{id}/archive", "/tasks/{task}/archive"),
        of("POST /tasks/{id}/unarchive", "/tasks/{task}/unarchive"),
        of("POST /tasks/{id}/restore", "/tasks/{task}/restore"),
        of("GET /tasks/{id}/scheduled-items", "/tasks/{blocked}/scheduled-items"),
        of("PUT /tasks/{blockingId}/blocks/{blockedId}", "/tasks/{task}/blocks/{blocked}"),
        of("PUT /tasks/{blockingId}/blocks/{blockedId}", "/tasks/{task}/blocks/{intruderTask}"),
        of("PUT /tasks/{blockingId}/blocks/{blockedId}", "/tasks/{intruderTask}/blocks/{task}"),
        of("DELETE /tasks/{blockingId}/blocks/{blockedId}", "/tasks/{task}/blocks/{blocked}"),
        of("DELETE /tasks/{blockingId}/blocks/{blockedId}", "/tasks/{task}/blocks/{intruderTask}"),
        of("DELETE /tasks/{blockingId}/blocks/{blockedId}", "/tasks/{intruderTask}/blocks/{task}"),
        of(
            "POST /scheduled-items",
            "/scheduled-items",
            "{\"taskId\": \"{task}\", \"date\": \"2026-11-18\"}"),
        of(
            "POST /scheduled-items",
            "/scheduled-items",
            "{\"taskId\": \"{blocked}\", \"date\": \"2026-11-18\","
                + " \"startTime\": \"14:00\", \"endTime\": \"15:00\"}"),
        of("PATCH /scheduled-items/{id}", "/scheduled-items/{entry}", "{\"date\": \"2026-11-18\"}"),
        of("PATCH /scheduled-items/{id}", "/scheduled-items/{item}", "{\"date\": \"2026-11-18\"}"),
        of("DELETE /scheduled-items/{id}", "/scheduled-items/{entry}"),
        of("DELETE /scheduled-items/{id}", "/scheduled-items/{item}"),
        of("PATCH /calendar-events/{id}", "/calendar-events/{event}", "{\"title\": \"Hacked\"}"),
        of("DELETE /calendar-events/{id}", "/calendar-events/{event}"));
  }

  static Stream<Attempt> attemptStream() {
    return attempts().stream();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("attemptStream")
  @DisplayName("another account's resource answers 404 and stays untouched")
  void otherAccountsResourceIsNotFound(Attempt attempt) {
    IsolationFixture fixture = new IsolationFixture();

    given()
        .spec(fixture.intruder.spec())
        .contentType(
            "PATCH".equals(attempt.method())
                ? "application/merge-patch+json"
                : ContentType.JSON.toString())
        .body(fixture.resolve(attempt.body()))
        .request(attempt.method(), fixture.resolve(attempt.path()))
        .then()
        .statusCode(404)
        .contentType("application/problem+json")
        .body("code", equalTo("http.404"));

    fixture.assertUntouched();
    fixture.assertVictimsUntouched();
  }

  @Test
  @DisplayName("every endpoint of the API has an isolation case, so a new one fails until it has")
  void everyEndpointHasOneCase() {
    Set<String> documented = new TreeSet<>(AuthProtectionTest.operations());
    documented.removeIf(
        operation -> operation.contains(" /auth/") || operation.contains(" /account"));
    Set<String> covered = new TreeSet<>(SCOPED_TO_CALLER);
    attempts().forEach(attempt -> covered.add(attempt.operation()));

    assertThat(covered).containsExactlyInAnyOrderElementsOf(documented);
  }

  @Test
  @DisplayName("lists never include another account's rows")
  void listsDoNotLeak() {
    IsolationFixture fixture = new IsolationFixture();

    List<String> initiatives = JsonPath.from(get(fixture, "/initiatives").asString()).getList("id");
    List<String> tasks = JsonPath.from(get(fixture, "/tasks").asString()).getList("id");
    JsonPath planner =
        JsonPath.from(get(fixture, "/planner?weekStart=" + IsolationFixture.WEEK).asString());

    assertThat(initiatives)
        .containsExactly(fixture.intruderInitiative)
        .doesNotContain(fixture.initiative);
    assertThat(tasks).containsExactly(fixture.intruderTask);
    assertThat(planner.getList("events")).isEmpty();
    assertThat(planner.getList("items")).isEmpty();
  }

  @Test
  @DisplayName("an introspection sheet is the caller's own: the other account's answers never show")
  void introspectionsAreScoped() {
    IsolationFixture fixture = new IsolationFixture();

    Response read = get(fixture, "/introspections/" + IsolationFixture.WEEK);
    assertThat(read.asString()).doesNotContain(IsolationFixture.SECRET);
    assertThat(JsonPath.from(read.asString()).<Object>get("updatedAt")).isNull();
    given()
        .spec(fixture.intruder.spec())
        .contentType(ContentType.JSON)
        .body("{\"answers\": [{\"key\": \"went_well\", \"answer\": \"Intruder text\"}]}")
        .put("/introspections/" + IsolationFixture.WEEK)
        .then()
        .statusCode(200);
    given()
        .spec(fixture.intruder.spec())
        .post("/introspections/" + IsolationFixture.WEEK + "/close")
        .then()
        .statusCode(200);

    fixture.assertUntouched();
  }

  @Test
  @DisplayName("what an account creates belongs to it alone")
  void createdRowsAreScoped() {
    IsolationFixture fixture = new IsolationFixture();
    given()
        .spec(fixture.intruder.spec())
        .contentType(ContentType.JSON)
        .body(
            "{\"title\": \"Intruder event\", \"date\": \"2026-11-17\","
                + " \"startTime\": \"11:00\", \"endTime\": \"12:00\"}")
        .post("/calendar-events")
        .then()
        .statusCode(201);
    given()
        .spec(fixture.intruder.spec())
        .contentType(ContentType.JSON)
        .body("{\"name\": \"Intruder initiative\"}")
        .post("/initiatives")
        .then()
        .statusCode(201);

    assertThat(
            JsonPath.from(given().spec(fixture.owner.spec()).get("/initiatives").asString())
                .getList("name"))
        .containsExactly("Isolation");
    fixture.assertUntouched();
  }

  private static Response get(IsolationFixture fixture, String path) {
    return given().spec(fixture.intruder.spec()).get(path);
  }
}
