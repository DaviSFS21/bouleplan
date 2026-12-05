# Step N spec: <title>

Branch `step-N/<topic>`, from `main`. Goal in one sentence: what the owner can do after this step that they cannot do now.

## Owner decisions
- **D1:** <decision, and the option chosen>.

## Out of scope
<What a reader might expect here but belongs to a later step.>

## Data
- New or changed tables and columns, with types, constraints and defaults (names follow the ERD in Notion).
- The migration file name (`V<n>__<what>.sql`) and how existing rows are migrated.
- Schema tests for every constraint.

## API
- Endpoints: method, path, request and response bodies, status codes, problem `code`s.
- Rules the entity enforces, and where the ports and adapters change.
- Configuration keys and environment variables, with defaults and what empty means.

## Web
- Routes and screens, with the pt-BR text that appears on them.
- Components touched, and the design-system tokens they use.
- Unit tests and end-to-end specs to add.

## Ops
- Compose, CI, deploy or documentation changes.

## Checks
- Every CI check, the full end-to-end suite, coverage near 99%, Sonar gate green.
- Step-specific proofs (for example: "the guard fails when <condition>").

## Planning decisions (binding for the implementers)
Decisions the coordinator took while planning, each with its reason. Where they conflict with the sections above, these win.
- **P1. <title>.** <decision>. <why>.

## File ownership
Agents share one working tree and never commit; the coordinator commits.
- **API track:** `api/**`.
- **Web track:** `web/**`.
- **Ops track:** `compose*.yaml`, `.env.example`, `deploy/**`, `.github/**`, the root `README.md`.

## Decisions to record in the pull request
- <Each decision a future reader would ask "why?" about.>
