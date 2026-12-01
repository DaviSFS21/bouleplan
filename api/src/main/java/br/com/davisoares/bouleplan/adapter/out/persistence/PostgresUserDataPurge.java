package br.com.davisoares.bouleplan.adapter.out.persistence;

import br.com.davisoares.bouleplan.application.port.out.UserDataPurge;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;

/** Deletes an account's rows with native SQL, children before parents. */
@ApplicationScoped
public class PostgresUserDataPurge implements UserDataPurge {

  private static final String OWNED_TASKS =
      "select t.id from task t join epic e on e.id = t.epic_id"
          + " join initiative i on i.id = e.initiative_id where i.user_id = ?1";

  private static final List<String> STATEMENTS =
      List.of(
          "delete from scheduled_item where task_id in (" + OWNED_TASKS + ")",
          "delete from task_blocker where blocking_task_id in ("
              + OWNED_TASKS
              + ") or blocked_task_id in ("
              + OWNED_TASKS
              + ")",
          "delete from task where id in (" + OWNED_TASKS + ")",
          "delete from epic where initiative_id in"
              + " (select id from initiative where user_id = ?1)",
          "delete from initiative where user_id = ?1",
          "delete from calendar_event where user_id = ?1",
          "delete from introspection where user_id = ?1",
          "delete from user_session where user_id = ?1",
          "delete from user_identity where user_id = ?1",
          "delete from login_token where email = (select email from app_user where id = ?1)",
          "delete from app_user where id = ?1");

  private final EntityManager entityManager;

  /** Wires the entity manager. */
  public PostgresUserDataPurge(EntityManager entityManager) {
    this.entityManager = entityManager;
  }

  @Override
  public void purge(UUID userId) {
    entityManager.flush();
    for (String statement : STATEMENTS) {
      entityManager.createNativeQuery(statement).setParameter(1, userId).executeUpdate();
    }
    entityManager.clear();
  }
}
