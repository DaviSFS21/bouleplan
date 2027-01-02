package br.com.davisoares.bouleplan.adapter.in.rest;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import br.com.davisoares.bouleplan.TestData;
import io.quarkus.test.junit.QuarkusTest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@QuarkusTest
class TaskInitiativeMoveResourceTest {

  private static final String EPIC_ID = "epicId";
  private static final String INITIATIVE_ID = "initiativeId";

  private String source;
  private String target;
  private String sourceEpic;
  private String targetEpic;
  private String taskId;

  @BeforeEach
  void prepare() {
    TestData.deleteAllInitiatives();
    source = TaskApi.initiativeId("Study");
    target = TaskApi.initiativeId("Home");
    sourceEpic = EpicApi.createId(source, "Design");
    targetEpic = EpicApi.createId(target, "Kitchen");
    taskId = TaskApi.createIdInEpic(source, "Write", sourceEpic);
  }

  private static String move(Object initiativeId, String epicId) {
    String epic = epicId == null ? "" : ", \"epicId\": \"" + epicId + "\"";
    return "{\"initiativeId\": \"" + initiativeId + "\"" + epic + "}";
  }

  @Test
  @DisplayName("a task moves to another initiative, without an epic unless one is named")
  void movesWithoutEpic() {
    TaskApi.patch(taskId, move(target, null))
        .statusCode(200)
        .body(INITIATIVE_ID, equalTo(target))
        .body(EPIC_ID, nullValue());

    TaskApi.get(taskId).body(INITIATIVE_ID, equalTo(target));
  }

  @Test
  @DisplayName("a task moves to a named epic of another initiative")
  void movesToNamedEpic() {
    TaskApi.patch(taskId, move(target, targetEpic))
        .statusCode(200)
        .body(INITIATIVE_ID, equalTo(target))
        .body(EPIC_ID, equalTo(targetEpic));
  }

  @Test
  @DisplayName("naming the current initiative alone keeps the epic")
  void sameInitiative() {
    TaskApi.patch(taskId, move(source, null)).statusCode(200).body(EPIC_ID, equalTo(sourceEpic));
  }

  @Test
  @DisplayName("an epic of a third place or an unknown initiative answers 404 and moves nothing")
  void refused() {
    TaskApi.patch(taskId, move(target, sourceEpic)).statusCode(404);
    TaskApi.patch(taskId, move(UUID.randomUUID(), null)).statusCode(404);

    TaskApi.get(taskId).body(INITIATIVE_ID, equalTo(source)).body(EPIC_ID, equalTo(sourceEpic));
  }

  @Test
  @DisplayName("a null initiative is malformed")
  void nullInitiative() {
    TaskApi.patch(taskId, "{\"initiativeId\": null}").statusCode(400);
  }
}
