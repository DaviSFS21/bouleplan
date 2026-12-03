# Bouléplan — web

Bouléplan frontend (Next.js App Router, TypeScript, pnpm).

## Requirements

- Node.js 22 or later (`.node-version`)
- pnpm 10 (exact version in `packageManager`; run `corepack enable`)

## Install

```bash
pnpm install --frozen-lockfile
```

## Development

```bash
pnpm dev
```

Opens at <http://localhost:3000>.

## Configuration

| Variable             | Default                 | What it does                                                                                                                                                                                                             |
| -------------------- | ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `API_URL`            | `http://localhost:8080` | Backend base URL, read at runtime. The route handler in `src/app/api/[...path]/route.ts` proxies `/api/*` to `${API_URL}/*`, so the browser only talks to the same origin.                                               |
| `SENTRY_DSN`         | empty                   | Sentry DSN of the web project, read at runtime on the server and handed to the browser by the root layout. Empty or absent: Sentry is not started at all (dev, tests, CI). Its origin is added to the CSP `connect-src`. |
| `SENTRY_ENVIRONMENT` | empty                   | Sentry `environment` (`production` or `staging`).                                                                                                                                                                        |
| `APP_VERSION`        | empty                   | Sentry `release`; the images bake in the commit SHA.                                                                                                                                                                     |

Nothing is configured at build time, so one image serves staging and production. Sentry runs with `sendDefaultPii: false`, no session replay and no tracing; `beforeSend` drops request cookies, headers and bodies and the user, and replaces email addresses in messages and exception values with `[email]`. Source maps are not uploaded.

The proxy forwards `Cookie`, `Origin`, `User-Agent` and `X-Forwarded-For` (Next.js fills the last one with the client address when no edge proxy sent it), returns every `Set-Cookie` of the API and passes redirects through untouched (Google sign-in). The path is decoded until stable and normalised (`;params`, dot segments, slashes, backslashes) before it is checked and forwarded, so the API reads exactly what was checked; it answers 404 for the API's management paths (only `/q/health/*` is reachable) and 400 for a path it cannot read.

## Health and security headers

- `GET /healthz` answers `200 {"status":"ok"}` when `${API_URL}/q/health/ready` answers 200 and `503 {"status":"unavailable"}` otherwise (also when the API does not answer within 3 s). It is never cached and never redirected to sign-in; the compose healthcheck, the deploy smoke check and the uptime monitor use it.
- `src/proxy.ts` sets an enforcing nonce CSP (`src/csp.ts`) on every page, the sign-in pages included, and passes the nonce to Next.js through the request headers. The root layout is rendered per request (`dynamic = 'force-dynamic'`) so the nonce reaches the framework scripts. `'unsafe-eval'` is allowed only in `next dev`.
- `next.config.ts` adds `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy` and `X-Frame-Options` to every route.
- `e2e/test.ts` wraps Playwright's `test`: any `securitypolicyviolation` or CSP console message in any context fails the spec, so every spec imports `test` and `expect` from `./test`.

## Design system

- Source of truth: `design-system/tokens.json` (Bouléplan Design System). Never edit `src/styles/tokens.css` by hand.
- `pnpm tokens` regenerates `src/styles/tokens.css` (committed); a test fails when it is stale.
- Tokens keep the design-system names as CSS custom properties: `--papel`, `--tinta`, `--space-4`, `--radius-md`, `--sombra-repouso`, `--type-titulo-pagina`... Use them in CSS Modules; never hard-code colors or sizes.
- Themes: `papel` (light) and `grafite` (dark). The system preference applies by default; `<html data-theme="papel|grafite">` forces one.
- Fonts come from `next/font/google` (Fraunces, Spectral, Work Sans) as `--font-display`, `--font-body` and `--font-ui`.
- Icons: use the `Icon` component (`@/components/icon/icon`), which fixes the Lucide stroke at 1.5 and sizes at 14, 16, 18 or 20.
- Brand: the header uses the lockups in `public/brand/` (the `-grafite` variants follow the theme); `src/app/icon.svg`, `src/app/apple-icon.png`, `public/icon-*.png` and `src/app/manifest.ts` carry the favicon and app icons.
- Motion: `motion` (`motion/react`) under `<MotionConfig reducedMotion="user">`. Durations and easings live in `src/components/motion/tokens.ts` (CSS transitions use the mirrored `--motion-*` and `--ease-*` properties in `globals.css`). Tests set `MotionGlobalConfig.skipAnimations`, so removals are immediate; wrap conditionally rendered motion children in `Presence`, never in `AnimatePresence` directly.
- Phones: panels and popovers are bottom sheets (`src/components/sheet`); drag the handle down or tap the veil to close. `Sheet` takes `open`, `onClose`, `label`, `children` and an optional `initialFocus`.
- Server state: TanStack Query, provided by `Providers` in the root layout.

## API client

- `src/api/schema.d.ts` is generated from `../contract/openapi.json`; never edit it by hand. `pnpm api:types` regenerates it (committed); a test fails when it is stale.
- `src/api/client.ts` is a typed `openapi-fetch` client on `/api`. Problem responses (`application/problem+json`) become an `ApiError` carrying `detail`.
- Tests mock HTTP with `msw` (`src/test/server.ts`, started in `vitest.setup.ts`); unmocked requests fail the test.

## Accounts

- There are no passwords: `/entrar` signs in with a one-time link or 6-digit code sent by email, or with Google when `GET /auth/config` says it is on. The link opens `/entrar/confirmar?token=`, which only signs in when the visitor presses "Entrar", because email scanners open links. A first sign-in asks "Como podemos te chamar?" before the board.
- `src/proxy.ts` (the Next.js 16 name for middleware) redirects every app route to `/entrar?volta=<path>` when the `__Host-bp_session` cookie is absent. It only checks presence; the API is the real gate, and any API call answering 401 sends the browser to `/entrar` too (`src/api/client.ts`). The sign-in pages render without the header and navigation.
- The header's reserved area holds the account menu (an avatar with the initial; name, email, "Minha conta" and "Sair"), in the compact top bar on phones. `/conta` renames the account, signs out of every device and deletes the account after a confirmation: the API purges it after 30 days and signing in again cancels the deletion.
- `src/api/auth.ts` holds the hooks, `src/components/auth/` the sign-in screens and `src/components/account/` the menu and the account page. After signing in or out the app does a full navigation, so nothing cached from the other session survives. The return path (`volta`) is accepted only when it is a path of this app.

## Screens

- `/` is the board (Quadro) and `/semana?semana=YYYY-MM-DD` the weekly planner (Semana). Both open the task panel through `?tarefa=<id>`.
- `/introspecto?semana=YYYY-MM-DD` is the weekly review sheet (Introspecto). Without the parameter it reviews the current week from Friday to Sunday and the previous week from Monday to Thursday. The summary of the week and the planning of the next one are derived on the client from `GET /tasks`; planning writes `plannedWeekStart` through the task update.
- The planner drags with `@dnd-kit/core` (pointer only); the drop rules are pure functions in `src/components/planner/planner-drop.ts`.
- The week draws the whole day (0h to 24h) and opens on the focal hours, 8h to 21h; the hours outside are shaded and deadline lines sit at 21h. A click or Enter on a block opens its edit popover (day, start and end), which saves through the same optimistic move as a drag.
- Dates are chosen in a calendar built on `react-day-picker` (`src/components/date-picker/`), a popover on a desktop and a sheet on a phone; there is no native date input.

## End-to-end tests

- `e2e/global-setup.ts` signs in as the owner (`E2E_OWNER_EMAIL`, default `owner@example.test`, the account the API seeds from `BOULEPLAN_OWNER_EMAIL`) with the code it reads from Mailpit (`MAILPIT_URL`) and saves the session to `e2e/.auth/owner.json` (git-ignored), which every spec reuses.
- `resetDatabase` keeps the owner and its sessions and deletes every other account, so specs sign in as `ana@example.test` and `bruno@example.test` (both invited) in their own contexts (`e2e/accounts.ts`). Requests from the specs' API helpers carry an `Origin`, as a browser would.
- `e2e/google-stub.ts` is a small Google OIDC stand-in (authorize, token with PKCE check, JWKS, RS256 ID token signed with a key made at start) that global setup runs on port 9099 (`GOOGLE_STUB_PORT`); the Google specs choose who it signs in as and skip when `/auth/config` says Google is off.
- The API trusts `X-Forwarded-For` from the local web server, so each sign-in sends its own address and the per-address limits never trip a test run.

## Checks

| Command              | What it does                                                   |
| -------------------- | -------------------------------------------------------------- |
| `pnpm lint`          | Strict type-aware ESLint; fails on any warning                 |
| `pnpm typecheck`     | Generates Next.js types (`next typegen`), then `tsc --noEmit`  |
| `pnpm format`        | Formats the project with Prettier                              |
| `pnpm format:check`  | Checks formatting (used in CI)                                 |
| `pnpm tokens`        | Regenerates `src/styles/tokens.css` from the design tokens     |
| `pnpm api:types`     | Regenerates `src/api/schema.d.ts` from the OpenAPI contract    |
| `pnpm test`          | Runs the Vitest suite                                          |
| `pnpm test:watch`    | Runs tests in watch mode                                       |
| `pnpm test:coverage` | Runs tests with coverage (`coverage/lcov.info`, read by Sonar) |
| `pnpm build`         | Production build                                               |
| `pnpm start`         | Serves the production build (`next start`)                     |

The production image runs the standalone output instead: after `pnpm build`, `node .next/standalone/server.js` serves the app (copy `.next/static` into `.next/standalone/.next/static` first). `pnpm start` is kept for local use and works with this output.

## Telemetry

Next.js telemetry is disabled by setting `NEXT_TELEMETRY_DISABLED=1` (CI already does). Locally:

```bash
export NEXT_TELEMETRY_DISABLED=1
```

## Language

All code, comments, tests and docs are in English. User-facing UI text is in Brazilian Portuguese.
