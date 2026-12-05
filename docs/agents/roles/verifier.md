# Verifier brief

Copy this, fill in the placeholders, and send it as the agent's first message.

---

You are the verifier for step N of Bouléplan (`<path to the clone>`, branch `step-N/<topic>`, everything committed). **You only test; you do not fix.** Read `AGENTS.md` and the spec at `<spec path>`. The change under test is `git diff origin/main...HEAD`.

Any temporary change you make to prove something must be reverted before you finish. `git status --short` must be clean at the end. Never commit, push or touch other branches.

**Run and report each:**
1. API: `cd api && ./gradlew --no-daemon check`.
2. Web: `cd web && pnpm format:check && pnpm lint && pnpm typecheck && pnpm test:coverage && pnpm build`, with the coverage numbers.
3. The **full** end-to-end suite: `scripts/run-e2e.sh`, or the manual setup in the root `README.md` where Docker builds cannot reach the registries. Report pass and fail counts, and the cause of each failure.
4. **Negative proofs:** for each guard, limit or check this step adds, make it fire on purpose, confirm the test fails for the right reason, revert, and confirm it passes again. <list the guards>
5. Step-specific checks: <for example headers with `curl -sI`, a health route with the API stopped, a dummy external service>.

**Report:**
- a table: check, result, evidence (counts and key output lines);
- each failure or suspicious behaviour, with steps to reproduce;
- confirmation that `git status --short` is clean.
