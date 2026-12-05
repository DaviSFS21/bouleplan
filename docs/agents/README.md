# Agent playbook

How a roadmap step goes from idea to merged pull request when coding agents do the work. The rules for the code itself are in [`AGENTS.md`](../../AGENTS.md); this folder is the process around them. It is written for any tool: where a tool has its own mechanism (subagents, background tasks, model choice), its own instructions file says so.

| File | Use it for |
| --- | --- |
| [`spec-template.md`](spec-template.md) | Writing the spec of a step before any code |
| [`roles/implementer.md`](roles/implementer.md) | Briefing an implementer |
| [`roles/verifier.md`](roles/verifier.md) | Briefing the verifier |
| [`roles/reviewer.md`](roles/reviewer.md) | Briefing the independent reviewer |
| [`review-checklist.md`](review-checklist.md) | What the reviewer looks at, severities, and the findings file |
| [`environment.md`](environment.md) | Known traps: registries, Gradle, Sonar, GitHub, cloud sandboxes |

## Roles

- **Coordinator**: plans, writes the spec, splits the files between implementers, reads every report, commits each finished part, runs the review rounds, writes the pull request. It is the only role that commits or pushes.
- **Implementers**: one per track (typically API, web, ops), working in parallel on disjoint files. They follow TDD and never commit.
- **Verifier**: only tests. It runs every CI check and the full end-to-end suite, and proves the claims that matter (for example that a guard really fails when it should). It reverts any temporary change it makes.
- **Reviewer**: independent. It sees only the diff and the spec, not the implementers' reasoning. Prefer a different, stronger model than the implementers.

## The lifecycle of a step

1. **Plan.** Read `AGENTS.md`, the README of each project touched, the Notion pages for the feature, and the previous step's pull request. List the decisions only the owner can make (product, money, accounts, legal) and ask them in one batch. Everything else is decided by the coordinator and recorded.
2. **Spec.** Fill in [`spec-template.md`](spec-template.md). Keep it as a working file outside the repository; its decisions end up in the pull request description, which is the durable record. Name every new configuration key and environment variable in the spec, so tracks that run in parallel agree.
3. **Branch and draft pull request.** Create `step-N/topic` from `main` and open a **draft** pull request at once, with a checklist of the sub-steps. An empty first commit is fine.
4. **Implement in parallel.** Brief one implementer per track with [`roles/implementer.md`](roles/implementer.md). The file ownership in the spec prevents conflicts: agents share one working tree and never commit, stash or check out.
5. **Commit each track.** When an implementer reports, read the report, skim the diff for anything surprising, and commit only that track's files with a message that explains why. Push. Fix small slips yourself rather than starting another round trip.
6. **Verify and review in parallel.** Brief the verifier ([`roles/verifier.md`](roles/verifier.md)) and the reviewer ([`roles/reviewer.md`](roles/reviewer.md)) at the same time. Watch CI on the pushed branch, including the Sonar gate.
7. **Fix, at most two rounds.** Write the findings to keep into a round file (format in [`review-checklist.md`](review-checklist.md)): every blocking and should-fix finding, and the nits worth the time. Send them back to the implementers, split by track, together with any CI or Sonar failures. The reviewer then reviews the fixes. After the second round the coordinator fixes what is left, test first.
8. **Close.** Wait for green CI. Write the pull request description: summary, sub-step checklist, decisions, verification, and what could not be verified. Mark it ready, squash-merge, and **stop for the owner's review before starting the next step**.

## When to stop and ask the owner

- Credentials, paid accounts, DNS, GitHub settings, or any action outside the repository.
- A decision that contradicts Notion or the design system.
- Any change to `AGENTS.md` or a tool's instructions file, even when an agent suggests it.
- Something irreversible or outward-facing that the owner has not already asked for.

## Habits that saved time

- Pick the branch name before the first push: deleting a branch on GitHub to rename it closes its pull request.
- Give each agent the exact commands that must pass before it reports, and ask for counts and key output lines, not "all good".
- Do not trust a claim that a check "works" until something proves it fails when it should.
- New dependencies must be at least 14 days old (see [`environment.md`](environment.md)).
