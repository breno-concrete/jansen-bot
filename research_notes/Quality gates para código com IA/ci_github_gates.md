# CI quality gates on GitHub for an AI-written Java 21 / Spring Boot 3.4 / Maven / Postgres+Flyway / Docker project (solo dev)

Research date: 2026-12-16. Prices and plan limits below are as reported by the cited pages around that date. Several came from third-party pages and are flagged as such. **The most important cross-cutting finding:** many GitHub-native security gates (CodeQL code scanning, dependency review, secret-scanning push protection, rulesets and branch protection) are **free on public repos but NOT available on a private repo owned by a GitHub Free personal account**. Repo visibility (and whether the owner pays for Pro) decides the whole design.

## 1. Baseline pipeline: `mvn verify` on PR, caching, Testcontainers for Postgres/Flyway

### Takeaway
Use `actions/setup-java@v6` (Temurin 21, `cache: maven`) plus `./mvnw -B verify` on `pull_request` and on `push` to main. Run Postgres/Flyway integration tests with Testcontainers plus Spring Boot's `@ServiceConnection`, so the real migrations run against a real Postgres in CI. JaCoCo `check` binds to `verify` by default, so one `mvn verify` runs the tests, the coverage gate and the static analysis that is bound to the same phase.

### Cited Findings
- `actions/setup-java` current major is **v6**. The README says v1–v4 are deprecated and calls v6 "the latest stable release"; v5 is the previous major. — [actions/setup-java README](https://github.com/actions/setup-java)
- README caching example (adapted to Java 21):
  ```yaml
  steps:
    - uses: actions/checkout@v7   # README shows v7; Claude Code docs examples use checkout@v6 — both majors appear in current docs
    - uses: actions/setup-java@v6
      with:
        distribution: temurin
        java-version: '21'
        cache: maven
    - run: mvn verify
  ```
  — [actions/setup-java README](https://github.com/actions/setup-java)
- With `cache: maven`, the cache key is `setup-java-<runner-os>-<node-arch>-<package-manager>-<file-hash>`, and the hash covers `**/pom.xml`, `**/.mvn/wrapper/maven-wrapper.properties` and `**/.mvn/extensions.xml`. Maven wrapper distributions (`~/.m2/wrapper/dists`) are cached separately. `cache-dependency-path` overrides the hashed files. — [actions/setup-java README](https://github.com/actions/setup-java)
- Spring Boot: annotate a container field with `@ServiceConnection` and connection details are created automatically, overriding connection properties. `PostgreSQLContainer` produces both `JdbcConnectionDetails` and `R2dbcConnectionDetails`. It needs the `spring-boot-testcontainers` test dependency. Pattern: `@Testcontainers @SpringBootTest class X { @Container @ServiceConnection static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>("postgres:16"); }`. The docs' own example uses Neo4j; the Postgres version is adapted from it. — [Spring Boot reference: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)
- `FlywayConnectionDetails` appears in the service-connection table, matched on `JdbcDatabaseContainer`. Flyway therefore gets its connection from the container. — [Spring Boot reference: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)
- Static `@Container` fields stop after the test class, and non-static fields stop after each test. Spring's cached `ApplicationContext` can then point to a stopped container. Spring recommends managing containers as Spring beans, or `@ImportTestcontainers`, so one container is reused across test classes. — [Spring Boot reference: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)
- JaCoCo `check` binds by default to the `verify` phase, and `haltOnFailure` defaults to `true`. — [JaCoCo check mojo](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html)

### Inferences
- A suggested minimal workflow, `.github/workflows/ci.yml` (job name `build`, used later as the required status check):
  ```yaml
  name: CI
  on:
    pull_request:
    push:
      branches: [main]
  concurrency:
    group: ci-${{ github.ref }}
    cancel-in-progress: true
  permissions:
    contents: read
  jobs:
    build:
      runs-on: ubuntu-latest
      timeout-minutes: 20
      steps:
        - uses: actions/checkout@v6
        - uses: actions/setup-java@v6
          with: { distribution: temurin, java-version: '21', cache: maven }
        - run: ./mvnw -B -ntp verify
        - uses: actions/upload-artifact@v4   # version not verified in this research
          if: always()
          with: { name: reports, path: '**/target/site/jacoco/**' }
  ```
- Ubuntu GitHub-hosted runners run Docker, which Testcontainers needs. I did not verify this against a 2026 source in this pass (see Gaps). The project already uses Docker Compose, so Testcontainers fits.
- Why this matters more with AI: an agent can say "tests pass" from its local context. A CI run on a clean machine is the first neutral check. Flyway migrations against real Postgres catch AI-written SQL or migration mistakes (wrong types, non-idempotent changes) that H2 or mocked repositories hide.

### Gaps
- I did not find a 2026 primary source confirming Docker on `ubuntu-latest`, or the Testcontainers Postgres module version. Check testcontainers.com docs.
- The current major of `actions/upload-artifact` was not verified.

## 2. Coverage: JaCoCo `check` thresholds; new code vs overall; pitfalls

### Takeaway
Gate on JaCoCo `check` with modest **overall** thresholds that ratchet up over time, and use an 80%-on-new-code rule as the main bar. Sonar's AI quality gate uses exactly that: coverage at least 80% and duplication at most 3% on new code. Coverage only shows code was executed, not that it was checked, so pair it with mutation testing (section 3).

### Cited Findings
- The `check` goal is configured with `<rules><rule><element>BUNDLE</element><limits><limit><counter>…</counter><value>COVEREDRATIO</value><minimum>…</minimum>`. The docs' example uses INSTRUCTION COVEREDRATIO with minimum 0.80. LINE and BRANCH are valid counters. — [JaCoCo check mojo](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html)
- Config adapted from that structure:
  ```xml
  <plugin>
    <groupId>org.jacoco</groupId>
    <artifactId>jacoco-maven-plugin</artifactId>
    <version>0.8.x</version> <!-- trunk docs show 0.8.17-SNAPSHOT (Dec 2026); use the latest release -->
    <executions>
      <execution><id>prepare</id><goals><goal>prepare-agent</goal></goals></execution>
      <execution><id>report</id><phase>verify</phase><goals><goal>report</goal></goals></execution>
      <execution><id>check</id><goals><goal>check</goal></goals>
        <configuration><rules><rule><element>BUNDLE</element><limits>
          <limit><counter>LINE</counter><value>COVEREDRATIO</value><minimum>0.70</minimum></limit>
          <limit><counter>BRANCH</counter><value>COVEREDRATIO</value><minimum>0.60</minimum></limit>
        </limits></rule></rules></configuration>
      </execution>
    </executions>
  </plugin>
  ```
  The numbers 0.70 and 0.60 are my suggested starting values, not from JaCoCo. JaCoCo's trunk docs are at 0.8.17-SNAPSHOT as of 2026-12-16. — [JaCoCo check mojo](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html)
- "Sonar way for agentic AI" quality gate, applied to **new code**: no new Reliability or Security issues at severity Low or higher; no new Maintainability issues at Medium or higher; no new Dependency Risks at Low or higher (this one needs the Advanced Security add-on); **coverage ≥ 80%**; **duplication ≤ 3%**. — [SonarQube Cloud: Quality gate for agentic AI](https://docs.sonarsource.com/sonarqube-cloud/standards/ai-code-assurance/quality-gate-for-agentic-ai)
- An older SonarQube Server 2025.1 page recommended also adding a coverage condition on **overall** code for AI-generated code, because AI code inside old code can be risky. — [SonarQube Server 2025.1: Quality gates for AI code](https://docs.sonarsource.com/sonarqube-server/2025.1/instance-administration/analysis-functions/ai-code-assurance/quality-gates-for-ai-code/) (search-snippet level)
- PIT also offers `coverageThreshold`, a line-coverage threshold at which the build fails. — [PIT Maven quickstart](https://pitest.org/quickstart/maven/)

### Inferences
- JaCoCo has no built-in "new code only" gate. Diff coverage needs SonarQube Cloud's new-code period or a PR-diff coverage tool. A solo dev on a private repo can use Sonar's free tier (section 5) for the new-code gate and keep JaCoCo `check` as a floor that blocks regressions.
- Pitfall, especially with AI: agents told to "reach 80%" tend to write tests that call code without meaningful asserts, or tests that mirror the implementation. Coverage rises while fault detection stays flat. Treat coverage as a minimum, use the mutation score as the quality signal, and exclude generated or config classes (DTOs, `@Configuration`, `Application.main`) so the metric isn't gamed by trivial tests.
- Ratchet: set the minimum just below current coverage and raise it as it grows. Never let an agent lower a threshold in `pom.xml` without human review (CODEOWNERS or PR review on `pom.xml` helps).

### Gaps
- I found no authoritative general recommendation for line vs branch thresholds outside Sonar's 80% on new code. The 0.70/0.60 starting values are judgment.
- No source was found for a free, maintained "diff coverage" GitHub Action. Not researched in depth.

## 3. Mutation testing with PIT (pitest-maven)

### Takeaway
PIT is the strongest guard against AI-written tests that execute code but assert nothing. Use `mutationCoverage` with `mutationThreshold`/`testStrengthThreshold` and `withHistory`. Note that **`scmMutationCoverage` appears to have been removed** from pitest-maven, and PR/diff-scoped runs now use Arcmutate's git plugins, which need a licence (free for OSS; a limited number given to commercial teams). For a small codebase, a full nightly or `workflow_dispatch` PIT run on core packages is a cheaper start.

### Cited Findings
- Coordinates: `org.pitest:pitest-maven`. Docs reference versions up to 1.17.3 (dry run mode). — [PIT Maven quickstart](https://pitest.org/quickstart/maven/)
- `mutationThreshold`: "Mutation score threshold at which to fail the build." The docs warn that equivalent mutations exist, so pick the threshold carefully. `testStrengthThreshold` fails on test strength = killed / (killed + survived), which ignores uncovered code. `coverageThreshold` is the line-coverage gate. `threads` defaults to 1. `targetClasses` takes globs. — [PIT Maven quickstart](https://pitest.org/quickstart/maven/)
- `withHistory` points history input and output to a project-specific temp file to speed up repeated analysis. Incremental analysis is described as experimental and is controlled by `historyInputFile`/`historyOutputFile`. — [PIT Maven quickstart](https://pitest.org/quickstart/maven/); [PIT incremental analysis](https://pitest.org/quickstart/incremental_analysis)
- The current Maven quickstart documents only `mutationCoverage` and the report goal, not `scmMutationCoverage`. — [PIT Maven quickstart](https://pitest.org/quickstart/maven/)
- A Feb 2025 pitusers mailing-list thread asks about "the removal of the scmMutationCoverage Maven goal". — [pitusers thread](https://groups.google.com/g/pitusers/c/PJ8kqod_8Q8) (search-snippet level; no definitive rationale seen)
- PR-scoped analysis: add `com.groupcdg` **pitest-git-plugin** as a dependency of the pitest plugin, and run in CI with `mvn -e -B -Ppitest -Dfeatures="+GIT(from[HEAD~1]), +gitci" test`. GitHub puts all PR changes in a single commit, so everything in the PR is analysed. `pitest-github-maven-plugin` posts results to the PR and needs a write token. JUnit 5 needs `pitest-junit5-plugin`. Pitest fails if the suite isn't green ("Mutation testing requires a green suite"). Base config: `failWhenNoMutations=false`, `timestampedReports=false`, and a `pitest` profile binding `mutationCoverage` to `test-compile`. — [PIT blog: pitest PR setup](https://blog.pitest.org/pitest-pr-setup/)
- Licensing for the git/GitHub plugins: request a licence from Arcmutate. It is free for open-source projects, and "a limited number" go to commercial teams. The licence file `cdg-pitest-licence.txt` goes in the repo root and need not be secret. No private-repo pricing is given. — [PIT blog: pitest PR setup](https://blog.pitest.org/pitest-pr-setup/)
- Henry Coles (PIT author) describes the PR plugins as creating comments and annotations directly in GitHub PRs. — [PIT blog: Don't let your code dry](https://blog.pitest.org/dont-let-your-code-dry) (search-snippet level)

### Inferences
- Suggested start without a licence, as a `pitest` Maven profile run nightly or on demand:
  ```xml
  <plugin>
    <groupId>org.pitest</groupId><artifactId>pitest-maven</artifactId><version>1.17.x</version>
    <dependencies><dependency><groupId>org.pitest</groupId><artifactId>pitest-junit5-plugin</artifactId><version>1.2.x</version></dependency></dependencies>
    <configuration>
      <targetClasses><param>com.example.bot.domain.*</param><param>com.example.bot.service.*</param></targetClasses>
      <withHistory>true</withHistory>
      <threads>4</threads>
      <mutationThreshold>60</mutationThreshold>
      <timestampedReports>false</timestampedReports>
    </configuration>
  </plugin>
  ```
  The version numbers and the 60% threshold are suggestions, not from the docs. The junit5-plugin version was not verified. Start where the current score is and ratchet up. Keep `withHistory` across CI runs by caching the history file with `actions/cache`.
- Why it matters for AI: an AI agent can produce tests with high line coverage whose asserts are trivial (`assertNotNull`) or missing. Surviving mutants show exactly which behaviour is untested, which makes them concrete feedback to hand back to the agent ("kill these mutants").
- Cost: PIT runs the relevant tests once per mutant, so runtime grows with codebase × test time. Testcontainers-based integration tests make it very slow. Restrict `targetClasses` to domain/service logic and exclude slow IT classes (`excludedTestClasses`).

### Gaps
- Arcmutate pricing for private commercial or personal repos was not found.
- The removal of `scmMutationCoverage` is inferred from the quickstart and a mailing-list thread. No release note confirming it was found.
- No benchmark of PIT runtime on Spring Boot projects was found.

## 4. Static analysis for Java (SpotBugs+FindSecBugs, PMD, Checkstyle, Error Prone+NullAway, Spotless)

### Takeaway
For a beginner who wants low noise: a formatter (Spotless with google-java-format or Palantir) removes style debates, and **Error Prone** gives high-signal compile-time bug checks that fail the build. Then add **NullAway** for the most common class of AI bugs (null handling) once the codebase has JSpecify annotations. SpotBugs+FindSecBugs is a good second layer. Checkstyle and PMD rule sets are the noisiest and are optional if Sonar is used.

### Cited Findings
- Error Prone **must run on JDK 21 or newer**. 2.42.0 is the latest version that runs on JDK 17. — [Error Prone installation](https://errorprone.info/docs/installation)
- Official Maven `compilerArgs`:
  ```xml
  <arg>-XDcompilePolicy=simple</arg>
  <arg>--should-stop=ifError=FLOW</arg>
  <arg>-Xplugin:ErrorProne</arg>
  <!-- necessary only if building with JDK21: https://github.com/google/error-prone/issues/5426 -->
  <arg>-XDaddTypeAnnotationsToSymbol=true</arg>
  ```
  `com.google.errorprone:error_prone_core:${error-prone.version}` goes in `annotationProcessorPaths`. — [Error Prone installation](https://errorprone.info/docs/installation)
- `.mvn/jvm.config` must hold the `--add-exports jdk.compiler/com.sun.tools.javac.{api,file,main,model,parser,processing,tree,util}=ALL-UNNAMED` and `--add-opens jdk.compiler/com.sun.tools.javac.{code,comp}=ALL-UNNAMED` lines when the compiler doesn't fork. If `<fork>` or toolchains is used, they go in `compilerArgs` as `-J` flags. — [Error Prone installation](https://errorprone.info/docs/installation)
- NullAway requires JDK 17+ and Error Prone 2.36.0+. It errors on load unless `-XepOpt:NullAway:AnnotatedPackages=...` is set. — [NullAway README](https://github.com/uber/NullAway) (via search snippet of NullAway docs/wiki)
- A JDK 21 caveat for the Error Prone `-Xplugin` path appears in a Gerrit build file (fix enabled by default from 21.0.8). This is a hint only. — [Gerrit tools/BUILD](https://gerrit.googlesource.com/gitiles/+/HEAD/tools/BUILD)

### Inferences
- NullAway is added with `<arg>-Xplugin:ErrorProne -Xep:NullAway:ERROR -XepOpt:NullAway:AnnotatedPackages=com.yourpkg</arg>` (the `-Xplugin` arg extended in one string) plus `com.uber.nullaway:nullaway` in `annotationProcessorPaths`. This is the commonly documented pattern but I did not fetch the exact snippet in this pass, so verify on the NullAway README.
- Suggested priority for a beginner: (1) Spotless `check` in `verify`, so formatting stays deterministic and AI diffs stay small and reviewable; (2) Error Prone with default ERROR checks; (3) SpotBugs + FindSecBugs at `threshold=Medium`, `failOnError=true`; (4) NullAway; (5) Checkstyle/PMD only if not using Sonar, since Sonar's Java rules overlap heavily.
- Why it matters for AI: agents write plausible code with subtle mistakes such as ignored return values, wrong `equals`, unchecked nulls from `Optional.get()` or repository lookups, and SQL string concatenation. Compile-time gates give fast, deterministic feedback the agent can fix in the same loop, because a local `mvn verify` reproduces exactly what CI runs.

### Gaps
- I did not fetch current SpotBugs, FindSecBugs, PMD, Checkstyle or Spotless plugin versions or official snippets (tool-call budget). Versions must be checked on their sites.
- No comparative noise study was found. The ranking above is judgment.

## 5. SonarQube Cloud quality gate ("Clean as You Code"), pricing, AI Code Assurance

### Takeaway
SonarQube Cloud is **free for public/OSS projects** and has a **free tier for private projects up to 50k LOC**, which covers a solo bot project. Its new-code quality gate and the "Sonar way for agentic AI" gate (6 conditions, coverage ≥ 80%, duplication ≤ 3%) are the simplest way to get a "new code" gate. The new code also needs to be marked as containing AI code.

### Cited Findings
- Free plan for private projects up to 50k LOC, "No card, no expiry". A third-party guide adds a limit of 5 organization members. — [Sonar plans and pricing](https://www.sonarsource.com/plans-and-pricing/sonarqube-cloud/); [dupple.com guide](https://dupple.com/learn/sonarqube-cloud-pricing) (third party)
- Team plan "starts at $34 per month" (previously $65), with a 14-day trial. Sources disagree; older third-party listings say $32. — [Sonar pricing page](https://www.sonarsource.com/products/sonarqube/cloud/pricing/) via search summary; verify on the page
- An OSS plan gives open-source organizations unlimited branch and PR analysis for free. — [Sonar subscription plans docs](https://docs.sonarsource.com/sonarqube-cloud/administering-sonarcloud/managing-subscription/subscription-plans)
- "Sonar way for agentic AI" replaces "Sonar way for AI code", which is now legacy. Its six new-code conditions are listed in section 2. The Dependency Risks condition needs Advanced Security, a separate add-on subscription on the Enterprise plan. Without it, that condition is grayed out and skipped. — [SonarQube Cloud: Quality gate for agentic AI](https://docs.sonarsource.com/sonarqube-cloud/standards/ai-code-assurance/quality-gate-for-agentic-ai)
- Projects must be "marked as containing AI-generated code", and you set AI standards before applying an AI-qualified gate. Any quality gate can be "qualified for AI Code Assurance". — [SonarQube Cloud: Quality gate for agentic AI](https://docs.sonarsource.com/sonarqube-cloud/standards/ai-code-assurance/quality-gate-for-agentic-ai); [SonarQube Server 2026.3: Quality gates for AI code](https://docs.sonarsource.com/sonarqube-server/2026.3/quality-standards-administration/ai-code-assurance/quality-gates-for-ai-code)

### Inferences
- For a private repo on a GitHub Free account, Sonar's free tier is likely the best substitute for the GitHub-native CodeQL and dependency gates, which aren't available there (section 6). It also gives a PR decoration status check that can be required.
- Typical Maven integration is `mvn verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar -Dsonar.projectKey=... -Dsonar.organization=...` with a `SONAR_TOKEN` secret and `fetch-depth: 0` on checkout. This is the standard pattern but was not re-verified in this pass.

### Gaps
- Which SonarQube Cloud plans (Free vs Team) include AI Code Assurance and the agentic AI gate was not confirmed.
- How "AI-generated code" marking works (manual project flag vs autodetection) was not confirmed.

## 6. Security: CodeQL, Dependabot, dependency review, secret scanning/push protection, OWASP dependency-check vs Trivy/Grype

### Takeaway
On a **public** repo, enable CodeQL default setup, Dependabot alerts and updates, dependency review, and secret scanning with push protection, all free. On a **private personal repo (GitHub Free or Pro)**, CodeQL code scanning, dependency review and push protection are **not available**. Only Dependabot remains. Fill the gap with SpotBugs+FindSecBugs or Sonar (SAST), OWASP dependency-check with an NVD API key or Trivy (SCA), and Trivy for the Docker image.

### Cited Findings
- Code scanning: "If you are on a GitHub Free or GitHub Pro plan, you can only use code scanning on repositories that are publicly available." Private repos need GitHub Team or Enterprise with GitHub Code Security. — [GitHub docs: Cannot enable CodeQL in a private repository](https://docs.github.com/en/code-security/how-tos/scan-code-for-vulnerabilities/troubleshooting/troubleshooting-analysis-errors/cannot-enable-codeql-in-a-private-repository)
- Code Security price: third-party sources say $30 per active committer per month (from April 2025). GitHub Code Quality, a separate product that went GA on 2026-07-20, is $10 per active committer per month, and CodeQL scans on Actions bill Actions minutes. — [GitHub Advanced Security billing docs](https://docs.github.com/en/billing/concepts/product-billing/github-advanced-security); [GitHub changelog: Code Quality GA](https://github.blog/changelog/2026-07-20-github-code-quality-is-now-generally-available?from=bd_signal); $30 figure only from third parties, e.g. [toolradar](https://toolradar.com/tools/codeql/pricing)
- Dependency review action: available "for all public repositories" and for private repos with GitHub Code Security or Advanced Security enabled (org-owned, Team or Enterprise Cloud). — [GitHub docs: Dependency review](https://docs.github.com/en/code-security/concepts/supply-chain-security/dependency-review); [actions/dependency-review-action](https://www.github.com/actions/dependency-review-action)
- The GitHub Advisory Database and Dependabot alerts and security updates are listed among features available on all plans. This is a heading-level reading. — [GitHub security features](https://docs.github.com/en/code-security/getting-started/github-security-features)
- Push protection is free and on by default for public repos. Secret scanning for private org repos needs GitHub Secret Protection (paid add-on on Team or Enterprise Cloud). User-owned private repos are covered only on Enterprise Cloud with Enterprise Managed Users. A free point-in-time secret risk assessment exists for organizations; it scans existing code but doesn't block pushes. — [GitHub blog: push protection GA and free for public repos](https://github.blog/news-insights/product-news/push-protection-is-generally-available-and-free-for-all-public-repositories/); [GitHub docs: secret scanning scope](https://docs.github.com/en/code-security/reference/secret-security/secret-scanning-scope); [GitHub docs: choosing Secret Protection](https://docs.github.com/en/enterprise-cloud@latest/code-security/securing-your-organization/understanding-your-organizations-exposure-to-leaked-secrets/choosing-github-secret-protection)
- 2026: AI-detected secret checks in push protection need paid GHSP or GHAS coverage and consume AI Credits after a billing change. — [GitHub changelog 2026-10-07: purpose-built model for leaked secret detection](https://github.blog/changelog/2026-10-07-purpose-built-model-for-leaked-secret-detection) (search-summary level)
- OWASP dependency-check moved from the NVD data feed to the NVD API in 9.0.0 (Jan 2024). Without an NVD API key, updates are "extremely slow". The fix is a free NVD key stored as a CI secret (`nvdApiKey`) plus caching the local DB in Actions. 9.1.0 masks the key in debug logs. Apache Pulsar reported downloads too slow to finish and be cached in GitHub Actions. — [DependencyCheck README](https://github.com/dependency-check/DependencyCheck); [Pulsar dev list](https://go.mail-archive.com/dev@pulsar.apache.org/msg18321.html); [bartwullems blog](https://bartwullems.blogspot.com/2024/05/owasp-dependency-check-improve-update.html)

### Inferences
- Public-repo setup: Settings → Code security → CodeQL "Default setup". Java/Kotlin default setup can analyse without a custom build; not verified for build-mode in this pass. Add `actions/dependency-review-action` on PRs with `fail-on-severity: high`. Push protection is on by default.
- Private-repo setup: `.github/dependabot.yml` with `package-ecosystem: maven`, `docker` and `github-actions` (weekly). Add Trivy (`aquasecurity/trivy-action`) scanning the built image and the filesystem with `exit-code: 1` and `severity: CRITICAL,HIGH`. Trivy keeps its own vulnerability DB and avoids the NVD API rate limit; not verified here. Add a local secret scanner such as gitleaks in CI; not researched in this pass.
- Why it matters for AI: agents add dependencies freely (sometimes outdated or hallucinated versions), copy insecure patterns, and can paste credentials into config. Automated SCA and secret gates catch these without relying on the reviewer noticing.

### Gaps
- No primary source was fetched comparing Trivy and Grype for Java/Maven SCA, or giving current `trivy-action` versions.
- The Java CodeQL `build-mode: none` support was not confirmed in this pass.
- Whether the free "push protection for users" setting covers pushes to a user's own private repos was not confirmed.

## 7. Repository settings: rulesets/branch protection on main, required checks, linear history, solo dev with PRs

### Takeaway
Rulesets on main can require a PR, require the `build` status check (strict, up to date), require linear history and block force-push. But **rulesets on private repos need GitHub Pro or higher**; GitHub Free only covers public repos. A solo dev should require PR + status checks but **not** required approvals (or at most 0), because a PR author can't approve their own PR, and "approval of most recent push" needs another person.

### Cited Findings
- "Rulesets are available in public repositories with GitHub Free and GitHub Free for organizations, and in public and private repositories with GitHub Pro, GitHub Team, and GitHub Enterprise Cloud." Push rulesets are narrower (Team plan for private or internal repos). — [GitHub docs: About rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets)
- Rulesets and classic branch protection rules work together, and all applicable rules are enforced. Admins, or roles with "edit repository rules", manage rulesets. — [GitHub docs: About rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets)
- Protections available: require PR reviews (number of approvals, code owner review); required status checks in strict mode (branch up to date with base) or loose mode; require linear history (squash or rebase only). By default admins are exempt, and "Do not allow bypassing the above settings" applies rules to them too. With "Require approval of the most recent reviewable push", the approval must come from someone other than the pusher. — [GitHub docs: About protected branches](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches)

### Inferences
- Solo dev recipe: a ruleset on `~DEFAULT_BRANCH` with "Require a pull request before merging" (0 approvals), "Require status checks to pass" (`build`, plus `sonar`, `trivy` and others as they are added, strict on), "Require linear history", "Block force pushes" and "Restrict deletions". Leave bypass empty, or add yourself with bypass "for pull requests only" for emergencies. Enable auto-merge and squash-only in repo settings. The agent then always works on a branch and opens a PR; CI must be green before merge; the human reviews the diff.
- If the repo stays private on GitHub Free, no server-side enforcement is possible. The choices are GitHub Pro, making the repo public, or self-discipline plus a local pre-push hook. I did not fetch a current Pro price.
- CI won't trigger on commits pushed with the default `GITHUB_TOKEN`, which matters if an agent in Actions pushes fixes. See section 8.

### Gaps
- The exact plan availability of classic branch protection on private Free repos wasn't stated on the fetched page. The rulesets doc is explicit.
- The current GitHub Pro price was not fetched.

## 8. AI code review in CI: Claude Code GitHub Action, Copilot code review, CodeRabbit (advisory vs blocking, cost)

### Takeaway
`anthropics/claude-code-action@v1` can run the official `code-review` plugin on every PR and post inline comments. It authenticates with an API key or a subscription OAuth token (`claude setup-token`, on Pro/Max/Ultra/Team/Enterprise), so a solo dev on a Claude subscription pays no per-token API cost, only Actions minutes. Treat all AI reviewers as **advisory** (comments, not required checks). They are non-deterministic and the same model family wrote the code. Deterministic gates (tests, coverage, PIT, static analysis, SCA) stay the blocking ones.

### Cited Findings
- Setup: run `/install-github-app` in Claude Code (github.com only; needs repo admin and `gh auth login`). It installs the Claude GitHub App, stores `ANTHROPIC_API_KEY` or `CLAUDE_CODE_OAUTH_TOKEN` as a repo secret, and opens a PR with `claude.yml` (@claude mentions) and optionally `claude-code-review.yml`. — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)
- `CLAUDE_CODE_OAUTH_TOKEN` authenticates with a Claude subscription (Pro, Max, Ultra, Team, Enterprise) and is generated with `claude setup-token`. With OAuth, "runs use your Claude subscription instead of API billing". — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)
- Official PR-review workflow:
  ```yaml
  name: Code Review
  on:
    pull_request:
      types: [opened, synchronize, ready_for_review, reopened]
  jobs:
    review:
      runs-on: ubuntu-latest
      permissions: { contents: read, pull-requests: read, issues: read, id-token: write }
      steps:
        - uses: actions/checkout@v6
          with: { fetch-depth: 1 }
        - uses: anthropics/claude-code-action@v1
          with:
            anthropic_api_key: ${{ secrets.ANTHROPIC_API_KEY }}   # or claude_code_oauth_token: ${{ secrets.CLAUDE_CODE_OAUTH_TOKEN }}
            plugin_marketplaces: "https://github.com/anthropics/claude-plugins-official.git"
            plugins: "code-review@claude-plugins-official"
            prompt: "/code-review:code-review --comment ${{ github.repository }}/pull/${{ github.event.pull_request.number }}"
            claude_args: '--allowedTools "mcp__github_inline_comment__create_inline_comment"'
  ```
  `--comment` posts inline comments, or one summary comment when nothing is found. Without it, findings only go to the run log. It skips drafts, closed PRs, trivial or automated PRs, and PRs it has already commented on. Before v2.1.229 the review went only to the log. — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)
- There is also a separate hosted "Code Review" product (automatic review on every PR without a workflow file) that uses the same Claude GitHub App. — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)
- The action rejects bot actors unless they're listed in `allowed_bots`, and requires the trigger user to have write access. CI doesn't run on commits pushed with the default `GITHUB_TOKEN`; let the action authenticate as the Claude App instead. — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)
- Cost controls: `--max-turns` in `claude_args`, workflow `timeout-minutes`, concurrency controls, and a concise `CLAUDE.md`. Each run costs Actions minutes plus API tokens, or subscription usage. — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)
- The repo README lists "Security-Focused Reviews (OWASP-aligned analysis)" among the solution patterns in `docs/solutions.md`. — [anthropics/claude-code-action](https://github.com/anthropics/claude-code-action)
- Copilot code review: from June 1, 2026, each review on a private repo also consumes GitHub Actions minutes, besides Copilot usage (premium requests, which third parties say became usage-based "AI Credits" from June 2026). — [GitHub changelog 2026-04-27](https://github.blog/changelog/2026-04-27-github-copilot-code-review-will-start-consuming-github-actions-minutes-on-june-1-2026/); [Codacy blog](https://blog.codacy.com/github-copilot-code-review-used-to-be-included-from-june-1st-you-pay-twice) (vendor/competitor)
- CodeRabbit: sources conflict. Several third parties say the free tier covers unlimited public and private repos with PR summaries, but line-by-line review needs Pro (~$24/dev/month annual; $30 monthly). CodeRabbit's docs page shows $12–15 per contributing dev. A Nov 2026 article names the plans Essentials, Team and Advanced. Legacy Lite and Pro plans were retired on 2026-06-08. — [CodeRabbit docs: plans](https://docs.coderabbit.ai/management/plans); [CodeRabbit docs: pricing](https://docs.coderabbit.ai/about/pricing); [dev.to pricing article](https://dev.to/rahulxsingh/coderabbit-pricing-in-2026-free-tier-pro-plans-and-enterprise-costs-1pc4) (third party)

### Inferences
- Advisory vs blocking: don't add the AI review job as a required status check. If you want a soft gate, have it label the PR or request changes, and resolve the comments before merging. Use a different model or prompt than the authoring agent (for example a review skill focused on spec traceability and test quality) to reduce correlated blind spots.
- For this user (already a Claude subscriber, based on the local Claude Code use) the OAuth-token path is likely cheapest. Copilot review adds Actions minutes on private repos, and CodeRabbit's free tier gives only summaries.

### Gaps
- No primary-source pricing for Copilot AI Credits per review was verified.
- CodeRabbit's current plan names and prices conflict across sources. Check docs.coderabbit.ai/management/plans.
- I didn't confirm whether the Claude "Code Review" hosted product is available on individual Pro/Max plans or only Team/Enterprise.

## 9. Commit conventions and automation for AI agents (Conventional Commits lint, PR templates linking spec tasks)

### Takeaway
Little primary research was done on this question (tool budget). Inferences only: enforce Conventional Commits (the repo already uses `feat(spec-001):`, `fix(bot):`, `docs(spec-001):`), use a PR template that forces a link to the spec task or requirement, and keep `CLAUDE.md` instructions aligned so the agent fills them in.

### Cited Findings
- The Claude Code action reads `CLAUDE.md` for code style, review criteria and project rules on every run, so define standards there. Issue templates "provide context up front" and reduce turns. — [Claude Code docs: GitHub Actions](https://code.claude.com/docs/en/github-actions)

### Inferences
- `.github/pull_request_template.md` with checkboxes: "Spec task: specs/001-.../tasks.md#T0xx", "Requirement(s) covered", "Tests added first (Y/N)", "Migrations added (Flyway V__)", "Breaking changes". A cheap CI step can fail the PR if the body lacks a `T\d+` task reference (e.g. `actions/github-script` or a `grep` on `github.event.pull_request.body`).
- Commit lint: with squash merges, lint the **PR title** (the squash commit message) instead of every commit, using a PR-title linting action (e.g. `amannn/action-semantic-pull-request`; not verified here) or commitlint. This fits AI agents, which produce many intermediate commits.
- Ordered rollout for this solo, AI-heavy project (judgment, from the findings above): (1) CI `mvn verify` with Testcontainers plus a required check on a PR-only main, which needs a public repo or GitHub Pro; (2) Spotless plus JaCoCo floor; (3) Dependabot plus Trivy image/fs scan; (4) Error Prone (then NullAway); (5) SonarQube Cloud free tier with a new-code gate (80% coverage, 3% duplication); (6) PIT nightly on domain/service packages, ratcheting `mutationThreshold`; (7) Claude code-review workflow, advisory; (8) PR template plus title lint.

### Gaps
- No primary source was fetched for commitlint, the semantic-PR-title action, or evidence that conventional commits improve AI-agent output. Treat this section as recommendations, not findings.
