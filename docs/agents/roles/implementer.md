# Implementer brief

Copy this, fill in the placeholders, and send it as the agent's first message.

---

You are the **<track>** implementer for step N of Bouléplan, a monorepo at `<path to the clone>` (branch `step-N/<topic>`, already checked out). Read `AGENTS.md`, the README of each project you change, and the spec at `<spec path>`. Its "Planning decisions" section is binding and overrides earlier sections.

**Your scope:** `<files and folders you own>`. Other agents edit `<their files>` in the same working tree at the same time. Never touch their files, and never run `git commit`, `git stash`, `git checkout` or anything else that changes the index or other people's files. The coordinator commits.

**What to build** (test first, every time):
1. <item, with the acceptance criteria and the test that proves it>
2. <item>

**Rules:**
- Everything in English except pt-BR UI text. Very few comments: only a non-obvious why, in one line.
- No weakened lint, Checkstyle, PMD or ArchUnit rule.
- Habits from [`../environment.md`](../environment.md#sonar-rules-we-keep-hitting).
- New dependencies at least 14 days old. Report the version and its publish date.

**Before you report**, these must pass:
- API: `cd api && ./gradlew --no-daemon spotlessApply check`
- Web: `cd web && pnpm format:check && pnpm lint && pnpm typecheck && pnpm test:coverage && pnpm build`
- <end-to-end specs or other proofs relevant to this track>

**Report back, concisely:**
- the files changed;
- each item, with the test that proves it;
- the exact configuration keys and environment variables added;
- check results, with counts;
- anything you decided differently from the spec, or could not do, with the reason.
