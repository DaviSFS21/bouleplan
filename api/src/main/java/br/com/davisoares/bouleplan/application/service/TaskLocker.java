package br.com.davisoares.bouleplan.application.service;

import br.com.davisoares.bouleplan.application.port.in.UpdateInitiativeCommand.Change;
import br.com.davisoares.bouleplan.application.port.out.CurrentUser;
import br.com.davisoares.bouleplan.application.port.out.EpicRepository;
import br.com.davisoares.bouleplan.application.port.out.InitiativeRepository;
import br.com.davisoares.bouleplan.application.port.out.TaskLocation;
import br.com.davisoares.bouleplan.application.port.out.TaskRepository;
import br.com.davisoares.bouleplan.application.port.out.UserLock;
import br.com.davisoares.bouleplan.domain.Epic;
import br.com.davisoares.bouleplan.domain.Initiative;
import br.com.davisoares.bouleplan.domain.Task;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Takes the row locks of a task write in the fixed order initiative, epic, task. Nothing is loaded
 * before its parent is locked. The epic and initiative of a task only change under the lock of its
 * initiative, so they are read again once that lock is held.
 */
@ApplicationScoped
class TaskLocker {

  private final TaskRepository tasks;
  private final EpicRepository epics;
  private final InitiativeRepository initiatives;
  private final CurrentUser currentUser;
  private final UserLock userLock;

  TaskLocker(
      TaskRepository tasks,
      EpicRepository epics,
      InitiativeRepository initiatives,
      CurrentUser currentUser,
      UserLock userLock) {
    this.tasks = tasks;
    this.epics = epics;
    this.initiatives = initiatives;
    this.currentUser = currentUser;
    this.userLock = userLock;
  }

  /** A task of the user in any state, whose epic and initiative are active, locked. */
  Optional<Task> lock(UUID id) {
    return lockLocationOf(id)
        .flatMap(location ->
            epics.findByIdAndInitiativeForUpdate(location.epicId(), location.initiativeId()))
        .filter(Epic::isActive)
        .flatMap(epic -> tasks.findByIdForUpdate(id));
  }

  /**
   * Like {@link #lock} for a task that is about to change epic or initiative. The current and the
   * target rows are locked by id order, so that opposite moves cannot deadlock. A new initiative
   * without an epic, or a {@code null} epic, means the implicit epic, created if there is none.
   */
  Optional<TaskMove> lockForMove(UUID id, Change<UUID> initiative, Change<UUID> epic) {
    Optional<TaskLocation> location =
        initiative.present() ? lockBothInitiatives(id, initiative.value()) : lockLocationOf(id);
    return location.flatMap(current -> {
      UUID targetInitiative = initiative.present() ? initiative.value() : current.initiativeId();
      boolean stays = !epic.present() && targetInitiative.equals(current.initiativeId());
      UUID targetEpic = stays ? current.epicId() : epic.value();
      Optional<Supplier<Epic>> target =
          stays
              ? currentEpic(current).map(found -> () -> found)
              : lockEpicsForMove(current, targetInitiative, targetEpic);
      return target.flatMap(chosen ->
          tasks
              .findByIdForUpdate(id)
              .filter(Task::isActive)
              .map(task -> new TaskMove(task, chosen.get())));
    });
  }

  private Optional<Epic> currentEpic(TaskLocation location) {
    return epics
        .findByIdAndInitiativeForUpdate(location.epicId(), location.initiativeId())
        .filter(Epic::isActive);
  }

  // The target is a supplier so that an implicit epic is only created for a task that moves.
  private Optional<Supplier<Epic>> lockEpicsForMove(
      TaskLocation location, UUID initiativeId, UUID targetEpicId) {
    UUID targetId =
        targetEpicId == null
            ? epics.findImplicitIdByInitiative(initiativeId).orElse(null)
            : targetEpicId;
    Map<UUID, Epic> locked =
        Stream.of(location.epicId(), targetId)
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .map(epicId ->
                epics.findByIdAndInitiativeForUpdate(
                    epicId,
                    epicId.equals(location.epicId()) ? location.initiativeId() : initiativeId))
            .flatMap(Optional::stream)
            .collect(Collectors.toMap(Epic::getId, Function.identity()));
    return Optional.ofNullable(locked.get(location.epicId()))
        .filter(Epic::isActive)
        .flatMap(current -> targetOf(locked, targetEpicId, targetId, initiativeId));
  }

  private Optional<Supplier<Epic>> targetOf(
      Map<UUID, Epic> locked, UUID targetEpicId, UUID targetId, UUID initiativeId) {
    Optional<Supplier<Epic>> target;
    if (targetEpicId == null) {
      target =
          Optional.of(
              targetId == null ? () -> newImplicitEpic(initiativeId) : () -> locked.get(targetId));
    } else {
      target =
          Optional.ofNullable(locked.get(targetEpicId))
              .filter(epic -> epic.getInitiativeId().equals(initiativeId))
              .filter(epic -> !epic.isImplicit() && epic.isActive())
              .map(epic -> () -> epic);
    }
    return target;
  }

  private Epic newImplicitEpic(UUID initiativeId) {
    Epic epic = Epic.createImplicit(initiativeId);
    epics.save(epic);
    return epic;
  }

  // The task may change initiative while this waits for the lock, so the location is read again.
  private Optional<TaskLocation> lockLocationOf(UUID taskId) {
    Optional<TaskLocation> seen = tasks.findLocation(taskId);
    boolean settled = false;
    while (!settled
        && seen.flatMap(location -> lockInitiative(location.initiativeId())).isPresent()) {
      Optional<TaskLocation> current = tasks.findLocation(taskId);
      settled =
          current.map(TaskLocation::initiativeId).equals(seen.map(TaskLocation::initiativeId));
      seen = current;
    }
    return settled ? seen : Optional.empty();
  }

  // The user lock keeps blocker writes, which lock two tasks in turn, out of this lock order.
  private Optional<TaskLocation> lockBothInitiatives(UUID taskId, UUID targetInitiativeId) {
    userLock.lock(currentUser.id());
    return tasks
        .findLocation(taskId)
        .filter(location ->
            Stream.of(location.initiativeId(), targetInitiativeId)
                .distinct()
                .sorted()
                .map(this::lockInitiative)
                .allMatch(Optional::isPresent));
  }

  private Optional<Initiative> lockInitiative(UUID initiativeId) {
    return initiatives
        .findByIdAndUserForUpdate(initiativeId, currentUser.id())
        .filter(Initiative::isActive);
  }

  /** A locked task and the locked epic it is going to. */
  record TaskMove(Task task, Epic target) {}
}
