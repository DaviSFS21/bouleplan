# Environment notes

Traps that cost time before. Most apply anywhere; the last section applies to cloud sandboxes with a proxy, where agents often run.

## Dependencies

- **14-day cooldown.** A new dependency or upgrade must have been published at least 14 days earlier. pnpm enforces it through `minimumReleaseAge` in `web/pnpm-workspace.yaml`. Never lower or bypass it. On the API side, check the publish date on Maven Central yourself.
- API versions live in `api/gradle/libs.versions.toml`, never in `build.gradle.kts`. Web versions are pinned exactly in `package.json`.
- GitHub Actions are pinned by full commit SHA, with the version in a comment. Tools that CI downloads are pinned by version and sha256.

## Gradle and Quarkus

- Always use `./gradlew --no-daemon …`, and never `--stop`: other agents may share the machine.
- Tests start PostgreSQL through Dev Services, so Docker must be running.
- Empty configuration strings count as missing in SmallRye Config. Inject optional settings as `Optional<String>`.
- A file a tool writes during a task must be one of the task's declared outputs, or a run restored from the build cache will not have it. `build/jacoco-report` is declared on `test` for this reason: without it, a commit that left `api/` untouched sent Sonar no API coverage, and the gate failed on `main`.

## Sonar rules we keep hitting

The quality gate fails on new issues, so write code that avoids them:

- Nesting no deeper than 5, and low cognitive complexity.
- In TypeScript, never pass a function reference straight to an array method: write `.map((x) => fn(x))`, not `.map(fn)`.
- In Java, no `==` on value types.
- No `now()` without a zone. Use the injected clock.
- Every click handler gets a key handler.
- No nested template literals.
- No regular expressions with super-linear backtracking. In JavaScript, prefer a plain scan. In Java, use possessive quantifiers and anchor where a match may start; also test a 200k-character input under a timeout.
- No restricted identifiers as names (`record`), and no unused parameters.
- Duplication stays at or below 3%.

## GitHub

- Read Sonar findings from the check-run annotations when sonarcloud.io is not reachable: `gh api repos/<owner>/<repo>/check-runs/<id>/annotations --jq '.[] | {path, start_line, title}'`.
- Merge with the full head SHA to avoid merging a commit CI never saw: `gh api -X PUT repos/<owner>/<repo>/pulls/<n>/merge -f merge_method=squash -f sha=<full sha>`.
- A pushed branch with no upstream needs `git branch -u origin/<branch>`. If the remote-tracking ref is missing, first run `git config --add remote.origin.fetch '+refs/heads/<branch>:refs/remotes/origin/<branch>'` and fetch.

## Cloud sandboxes behind a proxy

- **Docker Hub** answers 429 to anonymous pulls. Pull `mirror.gcr.io/library/<image>:<tag>` (or `mirror.gcr.io/<owner>/<image>`) and tag it with the name the compose files use.
- **Builds inside `docker build`** may have no network, so `scripts/run-e2e.sh` cannot build the images. Use the manual end-to-end setup in the root `README.md` instead: the API and web on the host, and PostgreSQL and Mailpit in containers.
- **GitHub GraphQL** may be blocked. Use the REST routes with `gh api`, for example `-F draft=true` to open a pull request as a draft.
- **Starting Docker without systemd:** `(setsid nohup dockerd > dockerd.log 2>&1 < /dev/null &)`, then wait for `docker info` to succeed.
- **Scratch files and downloaded tools** disappear when the container is replaced. Commit anything worth keeping, and keep specs and round files where the next session can find them.
