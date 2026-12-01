package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.TestUsers;
import br.com.davisoares.bouleplan.TestUsers.TestUser;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import java.util.Map;
import java.util.UUID;

/**
 * Two accounts and a full set of data for the first one, so a test can try everything of it as the
 * second one.
 */
@SuppressWarnings("PMD.AvoidDuplicateLiterals") // the fixture spells the REST paths it calls
final class IsolationFixture {

  static final String WEEK = "2026-11-16";
  static final String DAY = "2026-11-17";
  static final String SECRET = "Only the owner may read this";

  final TestUser owner = TestUsers.create("Owner", "owner-" + UUID.randomUUID() + "@example.test");
  final TestUser intruder =
      TestUsers.create("Intruder", "intruder-" + UUID.randomUUID() + "@example.test");

  final String initiative;
  final String epic;
  final String task;
  final String blocked;
  final String entry;
  final String item;
  final String event;
  final String intruderInitiative;
  final String intruderTask;

  IsolationFixture() {
    initiative = create(owner, "/initiatives", "{\"name\": \"Isolation\"}");
    epic = create(owner, "/initiatives/" + initiative + "/epics", "{\"name\": \"Epic\"}");
    task =
        create(
            owner,
            "/initiatives/" + initiative + "/tasks",
            "{\"title\": \"Mine\", \"epicId\": \"" + epic + "\"}");
    blocked = create(owner, "/initiatives/" + initiative + "/tasks", "{\"title\": \"Blocked\"}");
    given().spec(owner.spec()).put("/tasks/" + task + "/blocks/" + blocked).then().statusCode(204);
    entry =
        create(
            owner, "/scheduled-items", "{\"taskId\": \"" + task + "\", \"date\": \"" + DAY + "\"}");
    item =
        create(
            owner,
            "/scheduled-items",
            "{\"taskId\": \""
                + blocked
                + "\", \"date\": \""
                + DAY
                + "\", \"startTime\": \"09:00\", \"endTime\": \"10:00\"}");
    event =
        create(
            owner,
            "/calendar-events",
            "{\"title\": \"Dentist\", \"date\": \""
                + DAY
                + "\", \"startTime\": \"11:00\", \"endTime\": \"12:00\"}");
    given()
        .spec(owner.spec())
        .contentType(ContentType.JSON)
        .body("{\"answers\": [{\"key\": \"went_well\", \"answer\": \"" + SECRET + "\"}]}")
        .put("/introspections/" + WEEK)
        .then()
        .statusCode(200);
    intruderInitiative = create(intruder, "/initiatives", "{\"name\": \"Theirs\"}");
    intruderTask =
        create(
            intruder, "/initiatives/" + intruderInitiative + "/tasks", "{\"title\": \"Theirs\"}");
  }

  /** The ids a case can put in its path. */
  Map<String, String> placeholders() {
    return Map.of(
        "{initiative}", initiative,
        "{epic}", epic,
        "{task}", task,
        "{blocked}", blocked,
        "{entry}", entry,
        "{item}", item,
        "{event}", event,
        "{intruderTask}", intruderTask,
        "{week}", WEEK);
  }

  String resolve(String text) {
    String resolved = text;
    for (Map.Entry<String, String> placeholder : placeholders().entrySet()) {
      resolved = resolved.replace(placeholder.getKey(), placeholder.getValue());
    }
    return resolved;
  }

  private static String create(TestUser user, String path, String body) {
    return JsonPath.from(
            given()
                .spec(user.spec())
                .contentType(ContentType.JSON)
                .body(body)
                .post(path)
                .then()
                .statusCode(201)
                .extract()
                .asString())
        .getString("id");
  }

  /** Reads the owner's data back: nothing the intruder tried may have changed it. */
  void assertUntouched() {
    JsonPath initiativeJson = get("/initiatives/" + initiative);
    assertThat(initiativeJson.getString("name")).isEqualTo("Isolation");
    assertThat(get("/epics/" + epic).getString("name")).isEqualTo("Epic");
    JsonPath taskJson = get("/tasks/" + task);
    assertThat(taskJson.getString("title")).isEqualTo("Mine");
    assertThat(taskJson.getList("blocks")).containsExactly(blocked);
    assertThat(get("/tasks/" + blocked).getString("title")).isEqualTo("Blocked");
    JsonPath planner = get("/planner?weekStart=" + WEEK);
    assertThat(planner.getList("events.id")).containsExactly(event);
    assertThat(planner.getString("events[0].title")).isEqualTo("Dentist");
    assertThat(planner.getList("items.id")).containsExactlyInAnyOrder(entry, item);
    assertThat(planner.getString("items.find { it.id == '" + item + "' }.date")).isEqualTo(DAY);
    JsonPath sheet = get("/introspections/" + WEEK);
    assertThat(sheet.getString("answers.find { it.key == 'went_well' }.answer")).isEqualTo(SECRET);
    assertThat(sheet.<Object>get("closedAt")).isNull();
    assertThat(get("/initiatives/" + initiative + "/epics").getList("id")).containsExactly(epic);
    assertThat(get("/tasks/" + task + "/scheduled-items").getList("id")).isEmpty();
    assertThat(get("/tasks/" + blocked + "/scheduled-items").getList("id")).containsExactly(item);
  }

  private JsonPath get(String path) {
    return JsonPath.from(
        given().spec(owner.spec()).get(path).then().statusCode(200).extract().asString());
  }
}
