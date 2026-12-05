# Review checklist

## What to look at, in order

1. **Security.**
   - Authentication and isolation: another user's resource answers 404, never 403. Every endpoint is protected unless it is listed as public.
   - Secrets: where they live, file modes, logs, process lists.
   - Shell injection through inputs, variables or secrets in scripts and workflows.
   - Trust in the `workflow_run` and `workflow_dispatch` triggers, and the scope of `GITHUB_TOKEN` permissions.
   - Headers and the CSP, cookies, and the `X-Forwarded-For` chain.
   - Personal data reaching logs or third parties: emails, tokens in URLs, request bodies.
2. **Correctness that breaks a real use.**
   - Edge cases, concurrency and transactions.
   - Migrations on existing data.
   - Workflow conditions on every trigger path.
   - Restore and rollback paths.
   - Idempotent scripts.
   - Timeouts and memory limits.
3. **Spec conformance.**
   - Each owner decision and each planning decision is implemented as written.
   - Every departure from the spec is recorded with its reason.
4. **Code quality per `AGENTS.md`.**
   - English everywhere, with few comments.
   - Tests written first and covering the behaviour.
   - No weakened rules, design-system tokens only, and no duplicated logic.
5. **Documentation.** Could the owner follow each README or runbook without guessing? Look for commands that need a login the reader does not have, names that differ from the code, and missing steps.

## Severities

- **Blocking:** must be fixed before merge. This covers a real defect, a security hole, data loss, or a broken first use.
- **Should-fix:** worth fixing in this step. It is a real risk, but unlikely, or it has a workaround.
- **Nit:** small. Fix it only if it is cheap.

## Round file

The coordinator keeps the findings to fix in one file per round, split by track so each implementer gets only its part:

```markdown
# Step N review, round 1: findings to fix

## API track (api/**)
- B1 path/File.java: <problem>. <fix asked>. <test that proves it>.

## Web track (web/**)
- S2 web/src/x.ts: <problem>. <fix asked>.

## Ops track (deploy/**, .github/**)
- N3 deploy/server/x.sh: <problem>. <fix asked>.
```

`B`, `S` and `N` stand for blocking, should-fix and nit. Keep the reviewer's numbers, so round 2 can refer to them.
