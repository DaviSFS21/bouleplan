# Bouléplan API

Quarkus backend (Java 21, Gradle Kotlin DSL) with a relaxed hexagonal architecture.

## Running in development

Start Postgres from the `compose.yaml` at the repository root, then start Quarkus:

```bash
docker compose up -d db   # from the repository root
./gradlew quarkusDev
```

The `dev` profile connects to the PostgreSQL from the root `compose.yaml` on `localhost:5432`. Credentials (`DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`) and the sign-in settings (`BOULEPLAN_OWNER_EMAIL` is required) come from the root `.env` file (copy `.env.example`), which `build.gradle.kts` passes to `quarkusDev`.

Sign-in emails go to Mailpit: start it with `docker compose --profile dev up -d mailpit` and read them at http://localhost:8025.

## Verification

```bash
./gradlew check   # Spotless + Checkstyle + PMD + tests (incl. ArchUnit) + JaCoCo report
```

Tests use Dev Services (Testcontainers) with `postgres:17-alpine`; Docker must be running.

REST tests get the seeded owner's session (and the allowed `Origin`) from `OwnerSession`, unless the class is `@Anonymous` and sends its own through `TestUsers`. `TestClock` pins the time. Use cases called outside an HTTP request run as the owner (`OwnerFallbackCurrentUser`).

## Formatting

Java code is formatted with google-java-format through Spotless. `check` runs `spotlessCheck`, so
unformatted code fails the build. Fix it with:

```bash
./gradlew spotlessApply
```

## Architecture rules

`ArchitectureTest` (ArchUnit, plain JUnit 5, runs in `./gradlew test`) enforces the relaxed
hexagonal architecture on the production classes:

1. `domain` does not depend on `application` or `adapter`.
2. `application` does not depend on `adapter`.
3. Inbound adapters (`adapter.in`) and outbound adapters (`adapter.out`) do not depend on each other.
4. Inbound adapters use only inbound ports: no dependency on `application.service` or
   `application.port.out`.
5. `domain` does not depend on REST/HTTP APIs (`jakarta.ws.rs`, `io.quarkus.rest`,
   `org.jboss.resteasy`). JPA and Panache are allowed, because entities carry the business rules.
6. No dependency cycles between the top-level slices `domain`, `application` and `adapter`.

## Accounts and sign-in

There are no passwords: a user signs in with a one-time link and six-digit code sent by email, or with Google. Every endpoint except `/auth/config`, `/auth/email/*`, `/auth/google/*` and `/q/health/*` needs a session, and answers 401 `auth.required` without one (`quarkus.http.auth.permission.*` in `application.properties` protects everything by default; `AuthProtectionTest` walks the OpenAPI document to prove it).

- **Session**: an opaque 256-bit token in the cookie `__Host-bp_session` (`HttpOnly; Secure; SameSite=Lax; Path=/`, no `Domain`). Only its SHA-256 is stored (`user_session`). It lasts 30 days, sliding: the expiry and `last_seen_at` move forward at most once an hour, and the cookie is sent again then. `SessionAuthenticationMechanism` builds the Quarkus `SecurityIdentity` (principal name = user id) and `SessionCurrentUser` reads it, so use cases never see HTTP.
- **Email**: `POST /auth/email/start` always answers 202 with the same body. It emails a link (`APP_BASE_URL/entrar/confirmar?token=...`, which only the web page POSTs, never a GET, because mail scanners open links) and a code, to an existing account or, in invite-only mode, an invited email. A new email replaces the code (only the newest code is accepted) but earlier links stay valid until they expire. A token lasts 15 minutes and works once, by link or by code, whichever comes first; a code allows 5 wrong guesses per token and, over all tokens of an address, 10 wrong guesses a day (persisted in `login_token.attempts`), after which codes are refused and the 256-bit link still works. Starts for one address are serialized with a Postgres advisory lock, so the limit is exact. The email is sent after the commit that stores the token, from a worker thread, so a slow or failing SMTP server never changes the answer. A `login_token` row is kept even when nothing is sent, so the limits cannot reveal which emails exist. Eligibility is checked again at verification.
- **Google**: authorization code flow with PKCE; `state`, `nonce` and the verifier travel in the short-lived cookie `__Host-bp_oauth`. The ID token is verified with jose4j (signature through the JWKS, `iss`, `aud`, `exp`, `nonce`; `email_verified` is checked on the claims). Accounts are keyed by `sub`; an existing account with the same verified email is linked; a new one needs an invite. The endpoints answer 404 without `GOOGLE_CLIENT_ID`, and the callback always redirects to `APP_BASE_URL` (`/`, or `/entrar?erro=convite|google`).
- **Invite-only**: `BOULEPLAN_SIGNUP=invite` (default) with `BOULEPLAN_INVITED_EMAILS`, or `open`. Existing accounts can always sign in.
- **Limits**: 5 emails per address per 15 minutes (counted in `login_token`, so it survives restarts), 20 starts per client address per hour and 10 verifications per client address per 15 minutes (in memory). All three are configurable (`BOULEPLAN_AUTH_STARTS_PER_EMAIL`, `BOULEPLAN_AUTH_STARTS_PER_ADDRESS`, `BOULEPLAN_AUTH_VERIFIES_PER_ADDRESS`). The client address is the peer, unless the peer is in `BOULEPLAN_TRUSTED_PROXIES`: then every `X-Forwarded-For` line is read and it is the rightmost hop that is not a trusted proxy. A prefix length out of range fails at startup. The edge proxy in front of the web app must overwrite `X-Forwarded-For` with the real client address, because anything it passes through to the trusted web container could be forged.
- **CSRF**: besides `SameSite=Lax`, an unsafe method (anything but GET, HEAD, OPTIONS) must carry an `Origin` equal to `APP_BASE_URL`, else 403 `auth.origin`.
- **Deleting an account** (`DELETE /account`) stamps `deletion_requested_at` and revokes every session at once. Signing in again cancels it. A daily job (03:17 UTC) hard-deletes the accounts whose request is older than 30 days, with all their data, one transaction per account so one failure does not stop the others, and drops expired sessions and old login tokens.
- **Closed routes**: nothing under `/q` is served except `/q/health*` (a `deny` permission in `application.properties`; only the test profile opens it, so the tests can read the OpenAPI document).
- **Isolation**: every query is scoped to the current user, and another user's resource answers 404, never 403. `DataIsolationTest` tries every endpoint that takes an id as a second user, and fails when an endpoint has no case.

## REST API

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/auth/config` | 200 `{googleEnabled}`; public |
| `POST` | `/auth/email/start` | 202 `{status}`, the same for every address; body `{email}`; 400 `auth.email.invalid`; 429 `auth.rate-limited`; public |
| `POST` | `/auth/email/verify` | 200 `{user: {id, name, email}, isNew}` and the session cookie; body `{token}` or `{email, code}`; 400 `auth.code.invalid` or `auth.code.expired`; 429 `auth.rate-limited`; public |
| `GET` | `/auth/google/start` | 302 to Google, with the `__Host-bp_oauth` cookie; 404 when Google is not configured; public |
| `GET` | `/auth/google/callback` | 302 to `APP_BASE_URL` with the session cookie, or to `/entrar?erro=convite` or `/entrar?erro=google`; public |
| `GET` | `/auth/me` | 200 `{id, name, email}` |
| `POST` | `/auth/sign-out` | 204, revokes this session and clears the cookie |
| `POST` | `/auth/sign-out-everywhere` | 204, revokes every session of the account |
| `PATCH` | `/account` | 200 `{id, name, email}`; body `{name}`, 1 to 120 characters, trimmed: 400 `account.name.blank`, `account.name.too-long`, `account.name.invalid-characters` |
| `DELETE` | `/account` | 204, deactivates the account now and purges it after 30 days |

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/initiatives` | 200, active initiatives in creation order |
| `POST` | `/initiatives` | 201 with `Location: /initiatives/{id}`; body `{"name": "..."}` |
| `GET` | `/initiatives/{id}` | 200 if the initiative is active and the current user's, else 404 |
| `PATCH` | `/initiatives/{id}` | 200; JSON merge patch (`application/merge-patch+json` or `application/json`) of `name`, `description`, `overallDeadline`, `color`: absent keeps, `null` clears; active only, else 404 |
| `POST` | `/initiatives/{id}/archive` | 200; active only, else 404 |
| `POST` | `/initiatives/{id}/unarchive` | 200; archived (or already active: no-op), else 404 |
| `DELETE` | `/initiatives/{id}` | 204 (soft delete); active only, else 404 |
| `POST` | `/initiatives/{id}/restore` | 200; deleted (or not deleted: no-op), else 404 |

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/initiatives/{id}/epics` | 200, active named epics in creation order; 404 if the initiative is not active and the user's |
| `POST` | `/initiatives/{id}/epics` | 201 with `Location: /epics/{id}`; body `{"name": "..."}`; 404 as above |
| `GET` | `/epics/{id}` | 200 if the epic is named, active and in an active initiative of the user, else 404 |
| `PATCH` | `/epics/{id}` | 200; merge patch of `name`; active epic only, else 404 |
| `POST` | `/epics/{id}/archive` | 200; active epic only, else 404 |
| `POST` | `/epics/{id}/unarchive` | 200; archived (or already active: no-op), else 404 |
| `DELETE` | `/epics/{id}` | 204 (soft delete); active epic only, else 404 |
| `POST` | `/epics/{id}/restore` | 200; deleted (or not deleted: no-op, so an archived epic stays archived while the body looks active), else 404 |

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/tasks` | 200, active tasks whose epic and initiative are active, by priority (P1 first), deadline (none last), creation, id |
| `POST` | `/initiatives/{id}/tasks` | 201 with `Location: /tasks/{id}`; body `{"title": "...", "epicId": "uuid" (optional, null = implicit), "status": "to_do" (optional)}`; 404 if the initiative is not active and the user's, or `epicId` is not an active named epic of it |
| `GET` | `/tasks/{id}` | 200 if the task, its epic and its initiative are active and the user's, else 404 |
| `PATCH` | `/tasks/{id}` | 200; merge patch of `title`, `description`, `deadline`, `estimatedEffort`, `priority`, `status`, `isBlocked`, `epicId`, `plannedWeekStart`: absent keeps, `null` clears `description`, `deadline`, `estimatedEffort` and `plannedWeekStart`, and moves the task to the implicit epic for `epicId`; `null` on the others is 400 `http.400`; `epicId` must be an active named epic of the task's initiative, else 404; `plannedWeekStart` must be a Monday; active task only, else 404 |
| `POST` | `/tasks/{id}/archive` | 200; active task only, else 404 |
| `POST` | `/tasks/{id}/unarchive` | 200; archived (or already active: no-op), else 404 |
| `DELETE` | `/tasks/{id}` | 204 (soft delete); active task only, else 404 |
| `POST` | `/tasks/{id}/restore` | 200; deleted (or not deleted: no-op), else 404 |
| `PUT` | `/tasks/{blockingId}/blocks/{blockedId}` | 204, idempotent; 404 unless both tasks are active in an active epic and initiative of the user; 422 `task.blocker.self` or `task.blocker.cycle` |
| `DELETE` | `/tasks/{blockingId}/blocks/{blockedId}` | 204, idempotent (also when there is no link); 404 unless both tasks are reachable |

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/planner?weekStart=YYYY-MM-DD` | 200 `{weekStart, events, items}` for the 7 days from a Monday; items of visible tasks sorted by date, day-list order, then start; 400 `planner.week.invalid` if `weekStart` is missing, not a date or not a Monday |
| `POST` | `/calendar-events` | 201 with `Location: /calendar-events/{id}`; body `{title, date, startTime, endTime}` |
| `PATCH` | `/calendar-events/{id}` | 200; merge patch of the same fields (none can be `null`); 404 if it is not the user's |
| `DELETE` | `/calendar-events/{id}` | 204 (physical delete); 404 as above |
| `POST` | `/scheduled-items` | 201 with `Location: /scheduled-items/{id}`; `{taskId, date}` adds the task to the day list (`sortOrder` = highest of the user's day + 1, 0 first), `{taskId, date, startTime, endTime}` creates a dedicated block; 404 unless the task is active in an active epic and initiative of the user; 422 `scheduled-item.task-done`; 409 `scheduled-item.duplicate` or `scheduled-item.overlap` |
| `PATCH` | `/scheduled-items/{id}` | 200; merge patch of `date`, `startTime`, `endTime`, `sortOrder` (see below); same 404, 422 and 409 |
| `DELETE` | `/scheduled-items/{id}` | 204 (physical delete); 404 unless its task is reachable |
| `GET` | `/tasks/{id}/scheduled-items` | 200, the task's dedicated blocks on any date by date and start; 404 if the task is not reachable |

Times are `HH:mm` quarter hours from `00:00` to `23:45`, the start before the end on the same day
(`24:00` is a malformed request). Fixed events may overlap anything. Dedicated blocks of the user
cannot overlap on a date (`[start, end)`, so touching blocks are fine): 409 `scheduled-item.overlap`.
Only blocks of visible tasks count. A day-list entry has an order and no times, a block has both
times and no order. `PATCH` merges the sent fields into the item and the result decides its kind:
both times `null` is a day-list entry, both set is a block, one set is `scheduled-item.time.invalid`.
The no-overlap rule applies to planner writes (create, move, resize, entry to block), not to
restores: bringing a hidden task back restores its blocks as they were, even over newer ones, and a
later write into the shared time is refused while the other block is visible. A day-list entry
keeps its `sortOrder` on the same day, and is appended when it changes day, comes
from a block, or sends `sortOrder: null`; a number sets the order, and if another entry of the user has it, entries move by one: a reorder in the same day shifts those between the old and the new place (so moving back restores the list), an entry coming from elsewhere pushes those from that order upwards. A block
cannot have a `sortOrder`. Items of a task that is archived, deleted, or in an archived or deleted
epic or initiative are hidden, answer 404 and come back with it; an item of a task that is `done`
cannot be created or changed (422), but can be deleted.

| Method | Path | Result |
| --- | --- | --- |
| `GET` | `/introspections/{weekStart}` | 200 `{weekStart, answers: [{key, prompt, answer}], closedAt, updatedAt}`: the stored sheet, or an unsaved empty draft (`updatedAt` null) when there is none, never 404; 400 `introspection.week.invalid` unless `weekStart` is a Monday with a year from 1 to 9999 |
| `PUT` | `/introspections/{weekStart}` | 200; body `{"answers": [{"key", "answer"}]}` with the keys `went_well`, `went_badly`, `to_improve` at most once each; upserts the draft, keys not sent keep their answer and every stored prompt stays; answers are plain text of at most 10000 characters (CRLF/CR become LF); an unknown or duplicate key, extra fields or wrong types are 400 `http.400`; 400 `introspection.answer.too-long` or `introspection.answer.invalid-characters`; 409 `introspection.closed` |
| `POST` | `/introspections/{weekStart}/close` | 200, stamps `closedAt` (creating an empty sheet if there is none); 409 `introspection.closed` if already closed; 422 `introspection.week.future` if the week starts after the current week (UTC) |

A closed sheet is read-only. The server owns the question texts and stores each prompt with its answer when the sheet is created.

Every task JSON has `reservedMinutes` (the minutes of the task's visible dedicated blocks) and
`reservedByDeadlineMinutes` (the same, only blocks dated on or before the `deadline`; equal to
`reservedMinutes` when there is no deadline). The task list gets both with one grouped query.

A task without `epicId` goes to the initiative's implicit epic, created on demand and reused, even
when the initiative has named epics; the task JSON shows it as `epicId: null`. Every task JSON has `blocks` and
`blockedBy`: the ids of the visible tasks it blocks and that block it, in the order of `GET /tasks`.
Links to hidden tasks (archived, deleted, or in an archived or deleted epic or initiative) stay
stored and reappear with them, and they still count when checking for cycles. A task answers 404
whenever its epic or initiative is archived, deleted or not the user's; its own state is untouched
and it returns with them.

Implicit epics are never exposed. An epic answers 404 whenever its initiative is archived, deleted
or not the user's; its own state is untouched and it returns with the initiative.

Create and patch bodies are strict: unknown fields, mistyped values, unknown enum values, malformed
dates and duplicate keys are 400 `http.400`.

Errors are RFC 9457 `application/problem+json` with `type`, `title`, `status`, `detail` and `code`.
Clients show their own (pt-BR) text chosen by `code`, never `detail`.

| `type` | Status | `code` |
| --- | --- | --- |
| `/problems/rule-violation` | 400 | the domain rule: `initiative.name.blank`, `initiative.name.too-long`, `initiative.name.invalid-characters`, `initiative.description.too-long`, `initiative.description.invalid-characters`, `initiative.deadline.invalid`, `initiative.color.required`, `initiative.color.invalid`, `epic.name.blank`, `epic.name.too-long`, `epic.name.invalid-characters`, `task.title.blank`, `task.title.too-long`, `task.title.invalid-characters`, `task.description.too-long`, `task.description.invalid-characters`, `task.deadline.invalid`, `task.effort.invalid`, `task.planned-week.invalid`, `calendar-event.title.blank`, `calendar-event.title.too-long`, `calendar-event.title.invalid-characters`, `calendar-event.time.invalid`, `scheduled-item.time.invalid`, `planner.week.invalid`, `introspection.week.invalid`, `introspection.answer.too-long`, `introspection.answer.invalid-characters` |
| `/problems/rule-violation` | 409 | `scheduled-item.overlap`, `scheduled-item.duplicate`, `introspection.closed` |
| `/problems/rule-violation` | 422 | `task.blocker.self`, `task.blocker.cycle`, `scheduled-item.task-done`, `introspection.week.future` |
| `/problems/rule-violation` | 400 | `auth.email.invalid`, `auth.code.invalid`, `auth.code.expired`, `account.name.blank`, `account.name.too-long`, `account.name.invalid-characters` |
| `/problems/auth` | 401 | `auth.required` |
| `/problems/auth` | 403 | `auth.origin` |
| `/problems/auth` | 429 | `auth.rate-limited` |
| `/problems/malformed-request` | 400 | `http.400` |
| `/problems/http-error` | framework status (404, 405, 415...) | `http.<status>` |
| `/problems/internal` | 500 | `internal` (message logged, never returned) |

Descriptions normalize `\r\n` and a lone `\r` to `\n`; other control characters except `\t` are rejected.
Deadlines must have a year from 1 to 9999.

Writes to one initiative (update, archive, unarchive, delete, restore) load it with
`select ... for update`, so concurrent writes are serialized and none is lost.

Lock order: user, then initiative, then epic, then task (item and event writes: user first, then
the task chain). Epic writes lock the owning initiative
row first; task writes lock the initiative, the epic and the task (parent ids are read without
loading the child, and the task's epic is read again once the initiative is locked, because a move
changes it). A task create locks the initiative, which serializes the creation of the implicit epic.
An epic move locks the current and the target epic by id order, so opposite moves cannot deadlock.

Blocker writes lock the user's `app_user` row first, so the cycle check and the insert of two
concurrent writes never interleave (they may touch tasks of unrelated initiatives), and then both
tasks by id order. A link is refused with 422 `task.blocker.cycle` when the blocked task already
reaches the blocking one through stored links (a recursive query that includes hidden tasks).

Writes to `scheduled_item` and `calendar_event` (all of them, events included) lock the user's
`app_user` row first, so the overlap and duplicate checks and the order of two concurrent writes
never interleave, even for tasks of unrelated initiatives. A write to an item then takes the
initiative, epic and task locks of its task, in the order above, and the item row itself is only
read: every item write holds the user lock.

Concurrent creates are serialized per user: the use case locks the user's `app_user` row
(`select ... for update`) before choosing a color.

## API contract

The OpenAPI schema is committed at `contract/openapi.json` (repository root) and is the source for
the frontend client. The build generates it with `quarkus-smallrye-openapi`.

```bash
./gradlew checkContract    # fails if contract/openapi.json differs from the code (part of check)
./gradlew updateContract   # rewrites contract/openapi.json; commit the result
```

## Dependency versions

All versions live in `gradle/libs.versions.toml` (read by Dependabot). The Checkstyle, PMD, JaCoCo
and google-java-format entries are declared as libraries only so that Dependabot tracks them; the
build reads their versions to configure the Gradle plugins.

## Reports

- Checkstyle: `build/reports/checkstyle/`
- PMD: `build/reports/pmd/`
- Tests: `build/reports/tests/test/`
- JaCoCo XML (SonarQube), merging unit and `@QuarkusTest` coverage: `build/jacoco-report/jacoco.xml`
- Compiled classes (`sonar.java.binaries`): `build/classes/java/main`

## Production

Required environment variables: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `BOULEPLAN_OWNER_EMAIL`, `APP_BASE_URL`, `SMTP_HOST`, `SMTP_FROM`.

| Variable | Default | What it does |
| --- | --- | --- |
| `BOULEPLAN_OWNER_EMAIL` | none (required) | Email of the account that owns the data seeded before sign-in; Flyway placeholder `ownerEmail` of `V10` (tests use `owner@example.test`) |
| `BOULEPLAN_SIGNUP` | `invite` | `invite` or `open` |
| `BOULEPLAN_INVITED_EMAILS` | empty | Comma-separated emails that may create an account in invite-only mode |
| `APP_BASE_URL` | `http://localhost:3000` in dev, required in prod | Public address of the web app: email links, redirects and the `Origin` check |
| `BOULEPLAN_TRUSTED_PROXIES` | `127.0.0.1/32,::1/128` | Addresses or CIDR ranges allowed to set `X-Forwarded-For` (the compose files set the private ranges); the edge proxy must overwrite that header |
| `BOULEPLAN_AUTH_STARTS_PER_EMAIL`, `BOULEPLAN_AUTH_STARTS_PER_ADDRESS`, `BOULEPLAN_AUTH_VERIFIES_PER_ADDRESS` | `5`, `20`, `10` | The rate limits above |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM` | `localhost`, `1025`, empty, empty, `Bouleplan <no-reply@bouleplan.local>` | SMTP server of the sign-in emails (Mailpit in dev, Resend in production) |
| `SMTP_TLS` | `false` | `true` for implicit TLS (port 465) |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | empty | Google sign-in is off without them |
| `GOOGLE_REDIRECT_URI` | `APP_BASE_URL/api/auth/google/callback` | Callback registered with the Google client |
| `GOOGLE_ISSUER`, `GOOGLE_AUTHORIZATION_ENDPOINT`, `GOOGLE_TOKEN_ENDPOINT`, `GOOGLE_JWKS_URI` | Google's | Point the flow at a stub in tests and end-to-end runs |
| `MAIL_SUBJECT_PREFIX` | empty | Prepended verbatim to the sign-in email subject (staging sets `[homolog] `, with the trailing space) |
| `SENTRY_DSN` | empty | Sentry project DSN; errors are reported only when it is set (nothing is sent otherwise) |
| `SENTRY_ENVIRONMENT` | `production` | Sentry `environment` (`production` or `staging`) |
| `APP_VERSION` | empty | Sentry `release` (the images set the commit SHA); never exposed by the API |

Sentry sends no request bodies, cookies, headers or user data, strips email addresses from messages and exception values, and does no tracing. Console logs are JSON in production and plain text in dev and test.

Every optional variable may be unset or empty (Docker Compose passes an unset one as empty); `HardenedDeploymentTest` boots the API that way. Google's signing keys are cached for an hour and read again when a token names an unknown key.
