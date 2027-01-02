# Bouléplan — agent instructions

These instructions apply to any coding agent (Claude Code, Codex, Cursor, Copilot, Gemini…) and to humans working the same way. Tool-specific notes live in that tool's own file (for example `CLAUDE.md`).

Personal monorepo: `api/` (Quarkus) and `web/` (Next.js). Read the root `README.md` and the README of the project you are changing.

## Way of working
- **Autonomous mode** (since 2026-11-17): the owner does not review code step by step. Work slice by slice to the end of the roadmap: plan, implement (parallel agents), verify (all CI checks plus end-to-end tests), independent review, fix, pull request, green CI. Decide product questions from Notion and the design system and record each decision in the pull request description. Stop only for real blockers (credentials, GitHub settings, a decision that contradicts Notion).
- **Roles per slice:** a coordinator who plans, writes the spec, splits the files and commits; implementers (backend and frontend, in parallel); a verifier that only tests (every CI check plus Playwright end-to-end); and an independent reviewer that sees only the diff and the slice spec, ideally a different and stronger model than the implementers. Blocking findings go back to the implementer, at most two rounds.
- **The full process**, with the spec template, a brief for each role, the review checklist and known environment issues, is in [`docs/agents/`](docs/agents/README.md).
- Roadmap:
  - **Product (done, steps 1–12):** initiatives; initiative panel; phases (renamed to epics in step 11); task kanban; task panel and blockers; weekly planner (with a proposed design for the deadline-without-reserved-time alert); mobile and accessibility; Introspecto; production containers; interface polish.
  - **Launch:** 13 accounts, sign-in and data isolation (done); 14 production and staging on one OCI VM (done; runbook in `deploy/README.md`).
  - **Integrations and AI (next):** 15 two-way Google Calendar sync; 16 initial MCP server.
  - **Then:** 17 subscription and billing; 18 landing page and closed beta; 19 legal review (terms, privacy policy and LGPD, including the data processors listed in the step 14 pull request and those added by steps 15 and 16).
  - Read-only integrations (Jira, Notion, Businessmap) and in-app AI are out of scope.
- Each roadmap step gets its own branch and pull request. Branches are named `step-N/topic` in English kebab-case (for example `step-1/foundation`, `step-2/create-initiatives`). Choose the name before the first push: renaming a branch on GitHub by deleting it closes its open pull request. Open the pull request as a **draft** as soon as the step starts, keep its sub-step checklist up to date, and mark it ready for review only when the step is done.
- **Vertical slices**: one feature end to end (domain → API → screen) at a time.
- **TDD**: write the test before the code.

## Language
- **Everything in the repository is in English**: identifiers, comments, Javadoc/TSDoc, test names, config and CI comments, READMEs, ADRs, commit messages and pull request descriptions.
- The only exception is **user-facing UI text**, which is in Brazilian Portuguese (`pt-BR`).
- Write few comments. Comment only a non-obvious *why* in one short line; never restate what the code or config says. Reasoning belongs in commit messages and pull request descriptions.
- Table and column names follow the ERD (`initiative`, `epic`, `task`, `scheduled_item`…).

## Backend (`api/`)
- Java 21, imperative Quarkus (never reactive), Panache, PostgreSQL, Flyway (Flyway owns the schema; Hibernate never generates tables).
- Relaxed hexagonal architecture: the JPA/Panache entity carries the business rules (no duplicated domain class, no mapper); the separation lives in the ports (`application.port.in`/`out`) and adapters (`adapter.in.rest`, `adapter.out.persistence`). `domain` never depends on `adapter`.
- Strict Checkstyle (Google Java Style) and PMD: any violation fails the build. Never disable a rule without a justification in the config file itself; a suppression scoped to one class needs a one-line reason next to it.
- The architecture is enforced by ArchUnit (`ArchitectureTest`). Never weaken a rule to make code pass; fix the dependency instead.
- Format with `./gradlew spotlessApply` (google-java-format); `check` fails on unformatted code.
- All versions live in `api/gradle/libs.versions.toml` (Dependabot reads it). Never hard-code a version in `build.gradle.kts`.
- `./gradlew check` must pass before any commit. Tests start PostgreSQL through Dev Services (requires Docker).

## Frontend (`web/`)
- Next.js App Router, strict TypeScript, pnpm, Vitest + Testing Library.
- ESLint with `--max-warnings=0` and Prettier. Before committing: `pnpm format:check && pnpm lint && pnpm typecheck && pnpm test && pnpm build`.
- The UI follows the Bouléplan Design System: always use its tokens, never hard-coded colors or sizes.

## Data model (MVP)
Eleven tables: `app_user`, `user_session`, `login_token`, `user_identity`, `initiative`, `epic`, `task`, `task_blocker`, `scheduled_item`, `calendar_event`, `introspection`. The ERD and modeling decisions live in Notion ("Técnico & Roadmap" page), which is the source of truth. The points most likely to cause mistakes:
- Every task points to an `epic` ("Épico" in the UI; called phase before step 11); an initiative without named epics gets an implicit epic (`is_implicit = true`), which the UI hides.
- `is_blocked` is the task's own situation, independent of `status` (`to_do`, `in_progress`, `done`) and of `task_blocker`.
- Archive and delete are reversible (`archived_at`, `deleted_at`); only the item acted on gets the timestamp.
- `initiative.color` stores the token name, never the hex value.
- `app_user` (not `user`, a PostgreSQL reserved word). Real accounts: sign-in by an emailed link or code, or with Google, never passwords; sessions are server-side (only the token hash is stored). All data belongs to the signed-in user, and another user's resource answers 404, never 403.
- `introspection.answers` is `jsonb`: an ordered list of `{key, prompt, answer}`, keeping the question text with each answer.
