# Security / dependency vulnerability handling

This document records how this project handles known vulnerabilities (CVEs) in its
dependencies, and the result of the most recent full audit.

## Process

1. **Manual dependency updates.** Versions are bumped by hand, in batches (backend via
   `pom.xml`, frontend via `npm install` + a regenerated `package-lock.json`), and verified
   with the full test suites before committing. Dependabot PRs are deliberately disabled:
   [`.github/dependabot.yml`](.github/dependabot.yml) ignores every dependency in every
   ecosystem, so vulnerability detection relies on the manual audit below.
2. **Manual audit (this document).** For a point-in-time deep check (e.g. before a
   release, or when a fix requires a `dependencyManagement` override rather than a
   plain version bump — see below):
   - Backend: resolve the full, flat dependency list with
     `./mvnw dependency:list -DincludeScope=runtime -Dsort=true` (this is more
     reliable than `dependency:tree`, which collapses repeated transitive nodes).
     Cross-reference each `groupId:artifactId@version` against the
     [GitHub Advisory Database](https://github.com/advisories) (GraphQL:
     `securityVulnerabilities(ecosystem: MAVEN, package: "...")`, batchable via
     query aliases — `gh api graphql` works since it reuses the local `gh` auth).
     [OSS Index](https://ossindex.sonatype.org) is a free alternative but now requires
     an account (anonymous requests return `401`).
   - Frontend: `npm audit --json` (uses the GitHub Advisory Database directly, no
     extra tooling needed).
3. **Triage every hit — don't just read the range.** A dependency appearing in an
   advisory's vulnerable range does not automatically mean the *application* is
   exploitable. For each hit, check in order:
   - **Is our resolved version actually inside the vulnerable range?** (inclusive vs.
     exclusive bounds matter — several hits below were an exact off-by-one away from
     being "already patched".)
   - **Is the vulnerable feature/code path even reachable?** e.g. a Log4j2 API CVE
     doesn't apply if `log4j-core` isn't on the classpath and the app never touches
     Log4j2's `Message` types directly; a Cloud Foundry actuator CVE doesn't apply if
     the app isn't deployed to Cloud Foundry.
   - **Is there a fix version compatible with our stack?** Prefer the smallest bump
     that closes the CVE and stays inside what the current Spring Boot BOM otherwise
     expects, to avoid unrelated breakage.
4. **No update path → workaround, not silence.** If a library is genuinely affected
   and has no compatible fixed release, the mitigation must be to disable/gate the
   vulnerable feature, add input validation at the boundary, or pin an excluded
   transitive dependency — not to leave it unaddressed. (Not needed this round; see
   "Not affected" below for cases that looked scary but weren't reachable, and
   "Accepted risk" for the one case with no clean fix, which is low-severity and
   dev-only.)
5. **Verify, don't just patch.** Every version bump below was confirmed to exist on
   Maven Central, applied via the smallest possible change (a `dependencyManagement`
   override rather than replacing the whole Spring Boot BOM), and the full test suite
   (`./mvnw test`, 236 tests) was re-run afterwards.

## Audit: 2026-08-28

Scope: full resolved `compile`+`runtime` Maven dependency tree (122 artifacts) and the
frontend's `npm audit` report (678 packages, 46 of them production).

### Fixed this round (backend `pom.xml` → `dependencyManagement` overrides)

| Dependency | Was | CVE / GHSA | Severity | Why affected | Fix |
|---|---|---|---|---|---|
| `org.postgresql:postgresql` | 42.7.11 | [CVE-2026-54291](https://github.com/advisories/GHSA-j92g-9f8w-j867) | High | Our exact resolved version (42.7.11) sits inside the vulnerable range `>= 42.7.4, < 42.7.12`. Allows a network attacker to silently downgrade SCRAM channel-binding when the server offers a certificate algorithm the client doesn't recognize — relevant because the driver is the app's only path to Postgres in the `prod` profile (`docker-compose.yml`). | → **42.7.13** |
| `tools.jackson.core:jackson-databind` (+ `jackson-core`, `jackson-dataformat-yaml` for release-train consistency) | 3.1.4 | [GHSA-5gvw-p9qm-jgwh](https://github.com/advisories/GHSA-5gvw-p9qm-jgwh) | Moderate | Our version (3.1.4) is inside the inclusive range `>= 3.0.0, <= 3.1.4`. `@JsonView` can be bypassed for `@JsonUnwrapped` container properties on deserialization. This is Jackson 3.x (`tools.jackson`), the JSON engine Spring Boot 4 / `SecurityConfig` actually use for every `/api/**` request, not a stray transitive — but grepped the codebase and **no DTO uses `@JsonView`**, so the bypass isn't currently reachable. Patched anyway since it's a zero-risk bump and closes the gap before the annotation is ever introduced. | → **3.1.5** |
| `org.apache.logging.log4j:log4j-api` | 2.25.4 | [CVE-2026-49844](https://github.com/advisories/GHSA-qv9r-c865-cp47) | Moderate | Our version (2.25.4) is inside `>= 2.13.1, < 2.25.5`. Improper encoding of non-finite floats in `MapMessage` JSON serialization. Not reachable here: the app pulls in `log4j-to-slf4j` (a bridge to Logback), never `log4j-core`, and doesn't construct `log4j2.Message` objects directly — the vulnerable JSON layout code isn't on the classpath at all. Patched anyway (trivial, zero-risk). | → **2.25.5** |

All three were verified to resolve correctly (`dependency:list`) and the full backend
suite (236 tests) passes unchanged.

### Reviewed, not affected

Everything below appeared in at least one advisory's *vulnerable-range list* but our
resolved version is outside every range that applies to us:

- **`com.h2database:h2` 2.4.240** — patched long before 2.4.240 for both the H2
  console RCE (CVE-2021-42392) and the JNDI/XXE issues (CVE-2022-23221,
  CVE-2021-23463). Independent of the CVE fix, the app already treats the H2 console
  as dev-only in depth: `SecurityConfig.h2ConsoleEnabled` defaults to `false` and only
  `application-dev.yml` sets it `true`; `application-prod.yml` never does, and a
  deployment that accidentally falls back to the `dev` profile still can't expose an
  unauthenticated SQL console because the `permitAll`/CSRF-exempt rules are gated on
  the same property (see the comment on `SecurityConfig.h2ConsoleEnabled`).
- **Spring Framework 7.0.8 / Spring Security 7.1.0 / Spring Boot 4.1.0** — the
  2026 advisories batch (SpEL DoS, `AntPathMatcher` DoS, `UriComponentsBuilder` SSRF,
  JSP form-tag XSS, multipart smuggling, actuator auth-bypass variants, etc.) all list
  fixed versions at or below what's already in the tree — several (SpEL DoS/RCE,
  `AntPathMatcher` DoS, `UriComponentsBuilder` SSRF) are fixed in *exactly* 7.0.8,
  meaning we're already on the patched release, not one CVE-range below it. The
  Cloud Foundry actuator auth-bypass CVEs are additionally moot because the app isn't
  deployed to Cloud Foundry (no `VCAP_APPLICATION`), and the "default security filter
  chain has no authorization rule" CVE (CVE-2026-40976) doesn't apply because
  `SecurityConfig` defines an explicit `SecurityFilterChain` bean rather than relying
  on Boot's autoconfigured default.
- **`spring-boot-devtools` 4.1.0** — the remote-secret timing-attack CVE
  (CVE-2026-40972) needs `spring.devtools.remote.secret` configured, which this repo
  never sets; devtools is also `<optional>true</optional>` and excluded from the
  packaged/repackaged jar by the Boot Maven plugin, so it isn't even present in a
  built artifact.
- **`io.micrometer:micrometer-core` 1.17.0** — the HTTP/gRPC server instrumentation
  DoS (CVE-2026-40984/40983) advisory's newest listed vulnerable+patched pair is
  `1.16.5`→`1.16.6`; 1.17.0 postdates that entirely.
- **`org.yaml:snakeyaml` 2.6**, **`org.apache.commons:commons-{text,io,lang3,collections4}`**,
  **`org.apache.tomcat.embed:*` 11.0.22**, **`org.hibernate.validator:hibernate-validator` 9.1.0.Final**,
  **`org.liquibase:liquibase-core` 5.0.3**, **`ch.qos.logback:*` 1.5.34**,
  **`tools.jackson.core:jackson-core` (pre-override)** — all several major/minor
  versions past the last vulnerable range in every matched advisory.

### Accepted risk

- **`qs` (moderate, [GHSA-q8mj-m7cp-5q26](https://github.com/advisories/GHSA-q8mj-m7cp-5q26)) via `typed-rest-client` via `@stryker-mutator/core`** —
  `npm audit` flags this in the frontend, but it's nested three levels inside
  Stryker's own dependency tree (an Azure DevOps reporter integration, unrelated to
  how this repo runs mutation testing), it's a `devDependency` only (`npm test:mutation`,
  never bundled into `ng build` output), and `npm audit fix` has no non-breaking
  resolution available (confirmed via `--dry-run`) since Stryker itself hasn't
  bumped its pin on `typed-rest-client`. Zero production exposure; revisit next time
  `npm outdated` shows a new `@stryker-mutator/core` release.
  `npm audit` on the 46 production dependencies alone reports **0** vulnerabilities.

## Update: 2026-10-22

Routine dependency maintenance (not a full re-audit) bumped
`spring-boot-starter-parent` 4.1.0 → **4.1.2** and `spring-modulith.version` 2.1.0 →
**2.1.2** (latest stable patches in each line; 4.2.x/2.2.x are still pre-release
`-RC1`/`-M*` as of this date). Spring Boot 4.1.2's own BOM now natively manages
`org.postgresql:postgresql` at **42.7.14**, `log4j-api` at **2.25.5**, and
`jackson-bom` at **3.1.7** — all at or past the versions the 2026-08-28 overrides
above pinned to. The three `dependencyManagement` overrides were therefore removed
(keeping the stale `jackson-core`/`jackson-databind` 3.1.5 pin would have actively
*downgraded* below the BOM's own 3.1.7). `com.h2database:h2` was bumped via a
`h2.version` property override to **2.5.252** (Boot's BOM still manages 2.4.240;
h2 is dev/test-only here, not a CVE fix). `com.networknt:json-schema-validator`
3.0.7 → 3.0.8 and `org.pitest:pitest-maven` 1.30.0 → 1.30.1 were also bumped as
plain patch updates. Full backend suite (236 tests) re-run and green after every
change. `org.mapstruct:mapstruct` stays at 1.6.3 (next release is `1.7.0.Beta2`).

Frontend: `npm update` brought `@angular/*` 22.1.4 → 22.2.3/22.2.4, `eslint` →
10.13.0, `jsdom` → 30.1.3, `prettier` → 3.9.10, `vitest`/`@vitest/coverage-v8` →
4.1.12 (all within their existing `^`-range, no `package.json` change needed).
The exact-pinned `angular-eslint` 22.1.0 → **22.6.0** and `typescript-eslint`
8.68.0 → **8.72.0** were bumped explicitly (peer-compatible: angular-eslint 22.6.0
requires `typescript-eslint ^8.0.0`). `typescript` stays on `~6.0.2` and
`vitest`/`@vitest/coverage-v8` stay on the `4.x` line - `@angular/compiler-cli`
and `@angular/build` 22.x peer-require `typescript >=6.0 <6.1` and
`vitest ^4.0.8` respectively, so `typescript@7.x` and `vitest@5.x` (both
available upstream) would break the Angular toolchain.

This `npm update` incidentally surfaced a **new high-severity** finding:
`@angular/build` 22.2.4 (the latest stable release) depends on an *exact* pin of
`vite@8.3.0`, which is inside the vulnerable range `8.3.0 - 8.3.2`
([GHSA-9jrq-w75r-8gcw](https://github.com/advisories/GHSA-9jrq-w75r-8gcw) et al.,
cross-origin script execution / path traversal in Vite's dev server). No newer
stable `@angular/build` exists yet (only `22.3.0-next.*` prereleases). Fixed via
an `"overrides": { "vite": "8.3.5" }` entry in `frontend/package.json` - `vitest`
already allows `vite ^6 || ^7 || ^8`, so forcing the patched 8.3.x patch release
is a safe, non-breaking override. `npm audit` now reports only the pre-existing,
already-accepted `qs`/Stryker finding (see "Accepted risk" above). Full frontend
suite (408 tests), `ng build`, and `ng lint` re-run and green/unchanged after
every change (the 7 pre-existing lint errors are untouched legacy findings,
confirmed identical before and after this update via a throwaway `npm ci` against
the old lockfile).

## Reproducing this audit

```bash
# Backend: flat resolved list, then cross-reference each GAV against GH's advisory DB
./mvnw dependency:list -DincludeScope=runtime -Dsort=true

# Frontend
cd frontend && npm audit --json
```
