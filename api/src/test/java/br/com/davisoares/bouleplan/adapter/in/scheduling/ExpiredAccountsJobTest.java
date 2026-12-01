package br.com.davisoares.bouleplan.adapter.in.scheduling;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.davisoares.bouleplan.Anonymous;
import br.com.davisoares.bouleplan.TestClock;
import br.com.davisoares.bouleplan.TestUsers;
import br.com.davisoares.bouleplan.TestUsers.TestUser;
import io.quarkus.hibernate.orm.panache.Panache;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduler;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.path.json.JsonPath;
import io.restassured.specification.RequestSpecification;
import jakarta.inject.Inject;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@QuarkusTest
@Anonymous
class ExpiredAccountsJobTest {

  private static final String OWNED_TASKS =
      "select t.id from task t join epic e on e.id = t.epic_id"
          + " join initiative i on i.id = e.initiative_id where i.user_id = ?1";

  @Inject ExpiredAccountsJob job;
  @Inject Scheduler scheduler;

  private static String post(RequestSpecification spec, String path, String body) {
    return given()
        .spec(spec)
        .contentType(ContentType.JSON)
        .body(body)
        .post(path)
        .then()
        .statusCode(201)
        .extract()
        .asString();
  }

  /** Gives the user one row of every table that hangs off an account. */
  private static void fill(TestUser user) {
    RequestSpecification spec = user.spec();
    String initiative =
        JsonPath.from(post(spec, "/initiatives", "{\"name\": \"I\"}")).getString("id");
    String epic =
        JsonPath.from(post(spec, "/initiatives/" + initiative + "/epics", "{\"name\": \"E\"}"))
            .getString("id");
    String first =
        JsonPath.from(
                post(
                    spec,
                    "/initiatives/" + initiative + "/tasks",
                    "{\"title\": \"A\", \"epicId\": \"" + epic + "\"}"))
            .getString("id");
    String second =
        JsonPath.from(post(spec, "/initiatives/" + initiative + "/tasks", "{\"title\": \"B\"}"))
            .getString("id");
    given().spec(spec).put("/tasks/" + first + "/blocks/" + second).then().statusCode(204);
    post(spec, "/scheduled-items", "{\"taskId\": \"" + first + "\", \"date\": \"2026-11-17\"}");
    post(
        spec,
        "/scheduled-items",
        "{\"taskId\": \""
            + second
            + "\", \"date\": \"2026-11-17\", \"startTime\": \"09:00\", \"endTime\": \"10:00\"}");
    post(
        spec,
        "/calendar-events",
        "{\"title\": \"C\", \"date\": \"2026-11-17\","
            + " \"startTime\": \"09:00\", \"endTime\": \"10:00\"}");
    given()
        .spec(spec)
        .contentType(ContentType.JSON)
        .body("{\"answers\": [{\"key\": \"went_well\", \"answer\": \"x\"}]}")
        .put("/introspections/2026-11-16")
        .then()
        .statusCode(200);
  }

  private static long rows(UUID userId) {
    String[] counts = {
      "select count(*) from app_user where id = ?1",
      "select count(*) from initiative where user_id = ?1",
      "select count(*) from epic where initiative_id in"
          + " (select id from initiative where user_id = ?1)",
      "select count(*) from task where id in (" + OWNED_TASKS + ")",
      "select count(*) from scheduled_item where task_id in (" + OWNED_TASKS + ")",
      "select count(*) from task_blocker where blocking_task_id in (" + OWNED_TASKS + ")",
      "select count(*) from calendar_event where user_id = ?1",
      "select count(*) from introspection where user_id = ?1",
      "select count(*) from user_session where user_id = ?1",
      "select count(*) from user_identity where user_id = ?1",
    };
    long total = 0;
    for (String sql : counts) {
      total +=
          ((Number)
                  QuarkusTransaction.requiringNew()
                      .call(() ->
                          Panache.getEntityManager()
                              .createNativeQuery(sql)
                              .setParameter(1, userId)
                              .getSingleResult()))
              .longValue();
    }
    return total;
  }

  @Test
  @DisplayName(
      "an account is purged with all its data 30 days after the deletion request, not before")
  void purgesAfterThirtyDays() {
    TestUser leaving =
        TestUsers.create("Leaving", "leaving-" + UUID.randomUUID() + "@example.test");
    TestUser staying =
        TestUsers.create("Staying", "staying-" + UUID.randomUUID() + "@example.test");
    fill(leaving);
    fill(staying);
    Instant requested = Instant.now();
    TestClock.pin(requested);
    given().spec(leaving.spec()).delete("/account").then().statusCode(204);

    TestClock.pin(requested.plus(Duration.ofDays(29)));
    job.run();
    assertThat(rows(leaving.id())).isPositive();

    TestClock.pin(requested.plus(Duration.ofDays(31)));
    job.run();

    assertThat(rows(leaving.id())).isZero();
    assertThat(rows(staying.id())).isPositive();
  }

  @Test
  @DisplayName("the job is scheduled daily")
  void scheduled() {
    assertThat(scheduler.getScheduledJobs())
        .anyMatch(trigger -> trigger.getId().contains("ExpiredAccountsJob"));
  }
}
