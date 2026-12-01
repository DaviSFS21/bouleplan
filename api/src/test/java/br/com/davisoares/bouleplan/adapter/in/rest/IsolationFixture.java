package br.com.davisoares.bouleplan.adapter.in.rest;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.TestUsers;
import br.com.davisoares.bouleplan.TestUsers.TestUser;
import io.quarkus.hibernate.orm.panache.Panache;
import io.quarkus.narayana.jta.QuarkusTransaction;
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
  final String archivedInitiative;
  final String deletedInitiative;
  final String archivedEpic;
  final String deletedEpic;
  final String archivedTask;
  final String deletedTask;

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
    archivedInitiative = create(owner, "/initiatives", "{\"name\": \"Archived\"}");
    post(owner, "/initiatives/" + archivedInitiative + "/archive", 200);
    deletedInitiative = create(owner, "/initiatives", "{\"name\": \"Deleted\"}");
    delete(owner, "/initiatives/" + deletedInitiative);
    archivedEpic = create(owner, "/initiatives/" + initiative + "/epics", "{\"name\": \"Old\"}");
    post(owner, "/epics/" + archivedEpic + "/archive", 200);
    deletedEpic = create(owner, "/initiatives/" + initiative + "/epics", "{\"name\": \"Gone\"}");
    delete(owner, "/epics/" + deletedEpic);
    archivedTask = create(owner, "/initiatives/" + initiative + "/tasks", "{\"title\": \"Old\"}");
    post(owner, "/tasks/" + archivedTask + "/archive", 200);
    deletedTask = create(owner, "/initiatives/" + initiative + "/tasks", "{\"title\": \"Gone\"}");
    delete(owner, "/tasks/" + deletedTask);
    intruderInitiative = create(intruder, "/initiatives", "{\"name\": \"Theirs\"}");
    intruderTask =
        create(
            intruder, "/initiatives/" + intruderInitiative + "/tasks", "{\"title\": \"Theirs\"}");
  }

  /** The ids a case can put in its path. */
  Map<String, String> placeholders() {
    return Map.ofEntries(
        Map.entry("{initiative}", initiative),
        Map.entry("{epic}", epic),
        Map.entry("{task}", task),
        Map.entry("{blocked}", blocked),
        Map.entry("{entry}", entry),
        Map.entry("{item}", item),
        Map.entry("{event}", event),
        Map.entry("{intruderTask}", intruderTask),
        Map.entry("{intruderInitiative}", intruderInitiative),
        Map.entry("{archivedInitiative}", archivedInitiative),
        Map.entry("{deletedInitiative}", deletedInitiative),
        Map.entry("{archivedEpic}", archivedEpic),
        Map.entry("{deletedEpic}", deletedEpic),
        Map.entry("{archivedTask}", archivedTask),
        Map.entry("{deletedTask}", deletedTask),
        Map.entry("{week}", WEEK));
  }

  String resolve(String text) {
    String resolved = text;
    for (Map.Entry<String, String> placeholder : placeholders().entrySet()) {
      resolved = resolved.replace(placeholder.getKey(), placeholder.getValue());
    }
    return resolved;
  }

  private static void post(TestUser user, String path, int status) {
    given().spec(user.spec()).post(path).then().statusCode(status);
  }

  private static void delete(TestUser user, String path) {
    given().spec(user.spec()).delete(path).then().statusCode(204);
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
    assertThat(taskJson.getString("epicId")).isEqualTo(epic);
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

  /** The archived and deleted rows must still be archived and deleted. */
  void assertVictimsUntouched() {
    assertThat(stamped("initiative", "archived_at", archivedInitiative)).isTrue();
    assertThat(stamped("initiative", "deleted_at", deletedInitiative)).isTrue();
    assertThat(stamped("epic", "archived_at", archivedEpic)).isTrue();
    assertThat(stamped("epic", "deleted_at", deletedEpic)).isTrue();
    assertThat(stamped("task", "archived_at", archivedTask)).isTrue();
    assertThat(stamped("task", "deleted_at", deletedTask)).isTrue();
  }

  private static boolean stamped(String table, String column, String id) {
    return (boolean)
        QuarkusTransaction.requiringNew()
            .call(() ->
                Panache.getEntityManager()
                    .createNativeQuery(
                        "select " + column + " is not null from " + table + " where id = ?1")
                    .setParameter(1, UUID.fromString(id))
                    .getSingleResult());
  }
}
