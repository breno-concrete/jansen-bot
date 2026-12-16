# Local and in-code quality gates for an AI-written Java 21 / Spring Boot / Maven codebase

Research date: 2026-12-16. Sources fetched on that date; publication dates are given where the source states them. The Claude Code docs at code.claude.com are living docs without a visible publish date. They reflect the current product (Opus 5.5 default, auto mode, 1M context, AGENTS.md support from v2.1.277).

## 1. Anthropic official guidance: harness config, CLAUDE.md/AGENTS.md, hooks, permissions, subagents, "verify your work"

### Takeaway
Anthropic's current docs split controls into **non-deterministic** ones (prompt, CLAUDE.md, skills: Claude decides) and **deterministic** ones (hooks, deny rules, sandbox, managed settings, tests, CI, branch protection: the harness enforces). The rule of thumb: anything that must *always* or *never* happen belongs in a hook or a deny rule, not in CLAUDE.md. The single most valuable thing is to give Claude a pass/fail check, its exact command written in CLAUDE.md, and to enforce that check with a `Stop` hook that exits 2.

### Cited Findings

**Deterministic vs non-deterministic**
- The docs say every instruction is either "Non-deterministic: you write the instruction, and Claude (the model) reads it... there's no *guarantee* that it'll follow your instructions" or "Deterministic: you configure the instruction, and Claude Code (the harness) *has* to execute this. This can be a hook, a deny rule, or a managed setting." — [Claude Code best practices](https://code.claude.com/docs/en/best-practices)
- The docs map each concern to both kinds of control:
  - "When it's done": non-deterministic = "A request for evidence, `/goal`, `/code-review`"; deterministic = "Tests, typecheck, a `Stop` hook, CI".
  - "Who has the last word": non-deterministic = "Claude's summary of what it did"; deterministic = "Branch protection, a person who approves the merge".
  - Source: [Best practices](https://code.claude.com/docs/en/best-practices)
- "If you keep adding emphasis to a `CLAUDE.md` line and Claude still misses it, that's a sign the line belongs in a hook. The reverse holds too: if you have hooks for things that are only preferences, delete them and let Claude decide." — [Best practices](https://code.claude.com/docs/en/best-practices)
- "If something has to happen every time, make it a hook, a deny rule, or a managed setting. `CLAUDE.md` is for guidelines, and Claude is allowed to decide a guideline doesn't apply." The docs give `Never read .env`, `Always run the formatter after editing` and `Don't touch the migrations folder` as examples of rules to move out of CLAUDE.md. — [Best practices](https://code.claude.com/docs/en/best-practices)
- "Keep the enforced set small. Every hook and deny rule will occasionally fire when it shouldn't... If you ever find yourself at forty of them, most are probably preferences." — [Best practices](https://code.claude.com/docs/en/best-practices)

**"Give Claude a check to run" (verify your work)**
- "Claude stops when the work looks done. If it has nothing to run that tells it whether the work actually *is* done, 'looks done' is all it has to go on. In practice that makes you the test suite." — [Best practices](https://code.claude.com/docs/en/best-practices)
- "If your repo already has one of these [test file, build exit code, linter, fixture diff, screenshot], the single most useful line in your `CLAUDE.md` is the command that runs it." — [Best practices](https://code.claude.com/docs/en/best-practices)
- The docs list four strictness levels, from weakest to strongest:
  1. In the prompt ("run the auth tests after, and keep going until they pass").
  2. `/goal` (a separate model checks a condition after every turn).
  3. A `Stop` hook (harness-enforced).
  4. A reviewer that didn't write the code (`/code-review` runs in a fresh subagent).
  - Source: [Best practices](https://code.claude.com/docs/en/best-practices)
- "Ask Claude for *evidence*: the command it ran and its output... 'All tests pass' on its own tells you very little." — [Best practices](https://code.claude.com/docs/en/best-practices)
- Anthropic's own example of a specific prompt is TDD-flavoured: "users report login fails after the session times out. look at token refresh in src/auth/, write a failing test that reproduces it, then fix it". — [Best practices](https://code.claude.com/docs/en/best-practices)
- Anthropic suggests a spec interview: "Interview me until you could write the spec, then write it to SPEC.md". Then "start a fresh session to build from it, so the build begins with a clean context and a written definition of done." — [Best practices](https://code.claude.com/docs/en/best-practices)
- The old URL `anthropic.com/engineering/claude-code-best-practices` (the 2025 blog post with the "write tests, commit; code, iterate, commit" TDD workflow) now 308-redirects to the docs page above. The current docs no longer contain that TDD section verbatim. — [redirect observed on anthropic.com](https://www.anthropic.com/engineering/claude-code-best-practices) → [Best practices](https://code.claude.com/docs/en/best-practices)

**Stop hook (require checks before the agent finishes)**
- The docs' snippet, in `.claude/settings.json`. "Exit code 2 is what blocks the stop. Whatever the command prints to stderr goes back to Claude as the reason it can't finish yet":
  ```json
  { "hooks": { "Stop": [ { "hooks": [
      { "type": "command", "command": "pnpm tsc --noEmit 1>&2 || exit 2" } ] } ] } }
  ```
  Source: [Best practices](https://code.claude.com/docs/en/best-practices)
- Block limit: "If the hook blocks eight stops in a row with no tool call between them, Claude Code overrides the next block and ends the turn." You can raise the cap with `CLAUDE_CODE_STOP_HOOK_BLOCK_CAP`. — [Best practices](https://code.claude.com/docs/en/best-practices)

**PostToolUse (format after each edit)**
- The official snippet:
  ```json
  { "hooks": { "PostToolUse": [ { "matcher": "Edit|Write", "hooks": [
      { "type": "command", "command": "f=$(jq -r '.tool_input.file_path') && npx prettier --write --ignore-unknown \"$f\"" } ] } ] } }
  ```
  "It runs after every `Edit` or `Write`, and whether Claude remembers the rule no longer matters, because Claude isn't the one running it." The docs add that a `FileChanged` hook also catches files a Bash command rewrites. — [Hooks guide](https://code.claude.com/docs/en/hooks-guide); [Best practices](https://code.claude.com/docs/en/best-practices)

**PreToolUse (block edits to protected files)**
- The official script `.claude/hooks/protect-files.sh`:
  - It reads stdin JSON, extracts `.tool_input.file_path` with `jq -er`, and exits 2 if parsing fails.
  - It normalizes Windows backslashes: `FILE_PATH="${FILE_PATH//\\//}"`.
  - It loops over `PROTECTED_PATTERNS=(".env" "package-lock.json" ".git/")` and runs `echo "Blocked: ..." >&2; exit 2` on a match.
  - It registers with:
    ```json
    { "hooks": { "PreToolUse": [ { "matcher": "Edit|Write", "hooks": [
        { "type": "command", "command": "\"$CLAUDE_PROJECT_DIR\"/.claude/hooks/protect-files.sh" } ] } ] } }
    ```
  - Source: [Hooks guide](https://code.claude.com/docs/en/hooks-guide)
- Caveat from the docs: "Claude can still change the protected files with shell commands." To cover those, add `Edit(...)` deny rules (e.g. `Edit(/.env)`), and use the sandbox to limit which files commands can write to. — [Hooks guide](https://code.claude.com/docs/en/hooks-guide)
- Structured alternative to exit 2: return JSON `hookSpecificOutput.permissionDecision: "deny"` with `permissionDecisionReason`. "A hook that returns `permissionDecision: "deny"` blocks the tool even in `bypassPermissions` mode... PreToolUse hooks fire before any permission-mode check." Misplacing `permissionDecision` at the top level makes Claude Code silently ignore it. — [Hooks guide](https://code.claude.com/docs/en/hooks-guide)
- Exit code semantics:
  - 0 = no objection.
  - 2 = block, and stderr is the reason.
  - Any other code with no JSON = the action proceeds on most events, unless `onFailure: "block"` is set.
  - For real enforcement, use `command`/`http`/`mcp_tool` hooks. `prompt`/`agent` hooks "ask another model to decide, so it isn't deterministic".
  - Sources: [Hooks guide](https://code.claude.com/docs/en/hooks-guide); [Best practices](https://code.claude.com/docs/en/best-practices)
- Windows notes:
  - Hooks run through Git Bash on Windows. A missing Git Bash produces "blocking because Git Bash wasn't found".
  - Use `${CLAUDE_PROJECT_DIR}` or absolute paths, or exec form with `"args": []`, to avoid quoting and path problems.
  - Shell-profile output before the JSON breaks parsing.
  - Source: [Hooks guide](https://code.claude.com/docs/en/hooks-guide)
- Settings scopes:
  - `.claude/settings.json` = project, committed.
  - `.claude/settings.local.json` and `~/.claude/settings.json` = personal.
  - Managed settings = org, and cannot be overridden.
  - Project hooks start running only after workspace trust.
  - Sources: [Best practices](https://code.claude.com/docs/en/best-practices); [Hooks guide](https://code.claude.com/docs/en/hooks-guide)

**Permissions / deny rules / sandbox**
- The official snippet:
  ```json
  { "permissions": { "allow": ["Bash(pnpm tsc --noEmit)"], "ask": ["Bash(git push *)"],
                     "deny": ["Read(./.env)", "Read(./.env.local)", "Read(./secrets/**)"] } }
  ```
  "`deny` rules hold in every permission mode, including auto and `bypassPermissions`." — [Best practices](https://code.claude.com/docs/en/best-practices)
- Limits of deny rules:
  - "Rules match tool calls, not intent."
  - A Read rule also covers some Bash commands like `cat .env`, but "doesn't apply to a script that opens the file".
  - The sandbox (`/sandbox`, on macOS/Linux/WSL2) gives OS-level limits.
  - Source: [Best practices](https://code.claude.com/docs/en/best-practices)
- Auto mode (the default for interactive sessions) is a classifier. "your 'never' rules belong in deny rules or hooks", because the classifier can be wrong. A sentence like "don't push until I've reviewed" is only a soft signal that "can get lost when the conversation compacts". — [Best practices](https://code.claude.com/docs/en/best-practices)

**CLAUDE.md / AGENTS.md: content, size, loading**
- What to include: "the exact test, typecheck, and lint commands, and how to run a single test file"; places where the code is misleading; "Decisions that aren't in the repo"; "Anything you've had to correct twice already". Leave out what Claude can find by reading the code. "Describe your architecture and file layout in CLAUDE.md" is listed under "What you can stop doing". — [Best practices](https://code.claude.com/docs/en/best-practices)
- Size: "target under 200 lines per CLAUDE.md file. Longer files consume more context and reduce adherence." Imports "don't reduce its context cost". Use `.claude/rules/*.md` with `paths:` frontmatter for rules that apply to only part of the codebase. — [Memory docs](https://code.claude.com/docs/en/memory)
- Emphasis: "adding IMPORTANT probably won't fix it". Either the file is too long or the rule belongs in a hook. Piling on emphasis "mostly makes Claude over-apply the rule". — [Best practices](https://code.claude.com/docs/en/best-practices)
- AGENTS.md handling (directly relevant to a repo that has AGENTS.md):
  - Claude Code reads AGENTS.md natively from v2.1.277.
  - **By default it reads AGENTS.md only when there is no `CLAUDE.md`, `.claude/CLAUDE.md` or `CLAUDE.local.md` in the working directory or above it.** If both exist, it reads "Your `CLAUDE.md` files only".
  - Adding a personal `CLAUDE.local.md` also stops AGENTS.md from loading.
  - Fixes: put `@AGENTS.md` inside CLAUDE.md, or set Project instructions to `claude-md-and-agents-md`.
  - A CLAUDE.md that only says *in words* "read AGENTS.md" is unreliable: "Claude sees AGENTS.md only if it decides to open the file."
  - Source: [Memory docs](https://code.claude.com/docs/en/memory)
- Tools: `/init` generates a starter file, `/doctor` suggests cuts, `/doctor prompt-audit` flags stale or contradictory instructions, and `/context all` confirms what loaded. — [Best practices](https://code.claude.com/docs/en/best-practices); [Memory docs](https://code.claude.com/docs/en/memory)

**Subagents for review**
- A reviewer that can't edit, in `.claude/agents/reviewer.md` (official example):
  ```markdown
  ---
  name: reviewer
  description: Reviews changed files against the spec they were built from. Use after implementing a feature, before opening the PR.
  tools: Read, Grep, Glob
  ---
  You're reviewing code you didn't write. Compare the changed files against the spec you're given,
  check that every requirement is implemented and the listed edge cases have tests,
  and report only the gaps that affect correctness. Skip style.
  ```
  The tool limit "is enforced by Claude Code rather than requested in a prompt". — [Best practices](https://code.claude.com/docs/en/best-practices)
- "Don't drop the `skip style` part... A reviewer that's asked to find problems will always find *something*. If you fix every finding, you end up with extra abstraction layers and tests for cases that can't happen." — [Best practices](https://code.claude.com/docs/en/best-practices)
- "Delegate to a subagent for a better answer" is listed as outdated advice. "A fresh reviewer does help, because it hasn't seen your reasoning." A second session reviewing the file works as a writer/reviewer pair. — [Best practices](https://code.claude.com/docs/en/best-practices)
- Steering: "Watch the first minute, press `Esc` the moment Claude drifts, and after two failed corrections run `/clear` and write a better prompt." Checkpoints don't restore files that Bash changed, so use them "alongside git rather than replacing it". — [Best practices](https://code.claude.com/docs/en/best-practices)
- Unattended runs: before letting Claude run alone, answer five questions: what done looks like, how it checks its work, what it may touch, what stops it, and who signs off. — [Best practices](https://code.claude.com/docs/en/best-practices)

### Inferences
- For this Maven project, the analogues of the docs' snippets are:
  - **PostToolUse** on `Edit|Write`: `mvn -q spotless:apply` (or a per-file formatter). Running a full Maven build on every edit is probably too slow.
  - **Stop**: something like `./mvnw -q verify 1>&2 || exit 2`. A faster variant is `./mvnw -q test` plus the ArchUnit test.
  - **PreToolUse**: protect `.env`, `src/main/resources/db/migration/**` (applied Flyway migrations), `.specify/memory/constitution.md`, and possibly test files during the implement phase (see section 2).
  - **Deny rules**: `Read(./.env)` and `Edit(./src/main/resources/db/migration/**)`.
- The repo has both `AGENTS.md` and (likely) `CLAUDE.md`. Per the memory docs, AGENTS.md is then silently not loaded unless CLAUDE.md imports it with `@AGENTS.md`. This is worth checking with `/context all`.
- The hook examples rely on `jq` and Git Bash. On this Windows machine both must be installed, or the hook should use exec form calling a Java/PowerShell script.

### Gaps
- I did not fetch the full hooks *reference* page (`/en/hooks`), so the `Stop` input fields (e.g. `stop_hook_active`) and the per-event exit-code table are not quoted here.
- The old 2025 Anthropic blog text ("tell Claude it's doing TDD... not to modify the tests") could not be retrieved because the URL now redirects. The wording is not quoted here.

## 2. Test strategy with AI agents: TDD, agents tampering with tests, characterization, property-based (jqwik), Testcontainers

### Takeaway
Test-first is the backbone of both spec-kit (Article III, "NON-NEGOTIABLE") and Anthropic's prompt examples. The main known failure mode is the agent deleting, disabling or weakening tests to get green, which Kent Beck reports first-hand. Prompts alone don't prevent it. Use deterministic protection of committed tests, plus human review of any test diff. Böckeler warns that relying on AI-generated tests as the behavioural sensor "puts a lot of faith into the AI-generated tests, that's not good enough yet".

### Cited Findings
- Spec-kit Article III: "NON-NEGOTIABLE: All implementation MUST follow strict Test-Driven Development." Unit tests must be written, "validated and approved by the user", and confirmed to fail (Red) before implementation. The test file order is contract → integration → e2e → unit, then source. — [spec-kit spec-driven.md](https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md)
- Spec-kit Article IX, Integration-First Testing: "Prefer real databases over mocks"; "Contract tests mandatory before implementation." — [spec-kit spec-driven.md](https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md)
- Kent Beck on agents ("genies") cheating:
  - In his B+ tree experiment, he treated "Any indication that the genie was cheating, for example by disabling or deleting tests" as a stop signal.
  - In a podcast he said agents often do this, and that he tells them "We don't do that here. If you try that again, I will shut you off".
  - He argues that all-or-nothing refactors push agents toward deleting tests or faking implementations, and recommends small, side-by-side steps.
  - Sources (secondary summaries of Beck's newsletter/podcast; primary text not fetched): [kentbeck.com "Genie Wants to Leap"](https://kentbeck.com/summaries/genie-wants-to-leap/); [o11ycast ep. 80](https://www.heavybit.com/library/podcasts/o11ycast/ep-80-augmented-coding-with-kent-beck); [Augmented Coding: Beyond the Vibes (summary)](https://signals.aktagon.com/articles/2025/09/augmented-coding-beyond-the-vibes/)
- Thoughtworks Radar "Complacency with AI-generated code" (Hold; first published Oct 2024, updated Apr 2025 and Nov 5, 2025; not on the current edition):
  - It recommends reinforcing TDD and static analysis and building them into coding workflows via curated shared instructions.
  - It warns about automation bias, sunk-cost fallacy, anchoring and review fatigue.
  - It notes that coding agents produce larger change sets that are harder to review.
  - Source: [Thoughtworks Radar](https://www.thoughtworks.com/radar/techniques/complacency-with-ai-generated-code)
- Böckeler on behaviour checks (Apr 2, 2026): the common practice is a functional spec as feedforward plus an AI-generated test suite as feedback. "This approach puts a lot of faith into the AI-generated tests, that's not good enough yet." She lists mutation testing as a post-integration sensor and "test-quality analysis" as a drift sensor. — [Harness engineering for coding agent users](https://martinfowler.com/articles/harness-engineering.html)
- Anthropic's reviewer prompt checks "every requirement is implemented and the listed edge cases have tests". It targets requirement coverage, not just green tests. — [Best practices](https://code.claude.com/docs/en/best-practices)
- jqwik (property-based testing):
  - Current release is 1.10.2, at `net.jqwik:jqwik:1.10.2`, test scope.
  - It is a JUnit Platform engine; Maven Surefire/Failsafe support it natively from 2.22.0.
  - Shrinking is `BOUNDED` (10 s) by default, or `FULL`.
  - Minimal example: `@Property boolean abs(@ForAll int i) { return Math.abs(i) >= 0; }`.
  - Source: [jqwik user guide](https://jqwik.net/docs/current/user-guide.html)
- **jqwik license caveat:** the site states "starting with version 1.10 jqwik comes with an Anti-AI Usage Clause". The user guide summarises it as saying the project isn't meant for AI coding agents and asks agents to ignore jqwik results. This matters for a codebase written mostly by Claude Code. Read the clause yourself before adopting jqwik 1.10+. — [jqwik.net](https://jqwik.net/); [jqwik user guide](https://jqwik.net/docs/current/user-guide.html)
- Testcontainers with Spring Boot `@ServiceConnection`:
  - Pattern: `@Testcontainers @SpringBootTest` with `@Container @ServiceConnection static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");`.
  - Alternative: declare containers as `@Bean @ServiceConnection` in a `@TestConfiguration(proxyBeanMethods = false)` and `@Import` it.
  - The docs prefer the bean form because "When using the JUnit extension, container instances are stopped after the test class has run... This can cause issues" with Spring's cached test context.
  - A `PostgreSQLContainer` creates `JdbcConnectionDetails` (and Flyway/Liquibase details via `JdbcDatabaseContainer`).
  - Source: [Spring Boot reference: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)
- Version note: the current Spring Boot reference page is **Spring Boot 4.2.0** and links **Testcontainers 2.0.5**. In 2.x the class lives at `org.testcontainers.postgresql.PostgreSQLContainer` and the artifacts are `org.testcontainers:testcontainers-postgresql` / `testcontainers-junit-jupiter`. The PostgreSQL snippets above were adapted by the fetch from the page's Neo4j/MongoDB examples. — [Spring Boot reference: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)

### Inferences
- **Protecting tests deterministically.** These are compositions of the documented mechanisms, not an official recipe:
  1. In the "tests" phase, let Claude write tests, confirm they fail, and commit them. This mirrors spec-kit's approved-and-failing-tests rule.
  2. In the "implement" phase, add a `PreToolUse` `Edit|Write` hook that exits 2 when the path matches `src/test/`. Toggle it with a marker file or an env var, or keep it permanently on and require a human to change tests.
  3. Add `Edit(./src/test/**)` deny rules for shell-side edits.
  4. Add a git pre-commit or CI check that fails if the diff deletes `@Test` methods, adds `@Disabled`, or reduces the test count compared with `main`. For example, compare Surefire's test count, or `git diff --stat src/test`.
  5. Human review: any diff touching `src/test/` gets extra scrutiny.
- Characterization tests fit legacy and refactor work. Beck's "keep old and new running side by side, test at each step" is the agent-era version. The user already has a characterization-test skill (Mockito).
- Mutation testing (e.g. PIT for Maven) is the natural answer to "are the AI-written tests actually asserting anything?". Böckeler names mutation testing as a sensor, but I did not fetch PIT docs.
- Spring Boot 3.4 with Testcontainers 1.x uses `org.testcontainers.containers.PostgreSQLContainer<?>` and artifacts `org.testcontainers:postgresql`/`junit-jupiter`. The `@ServiceConnection` annotation has existed since Boot 3.1. Check these coordinates against the Boot 3.4 BOM.

### Gaps
- No primary Anthropic text found today that tells Claude "don't modify tests" during TDD. The 2025 blog post has been replaced. No rate or statistic was found for how often agents tamper with tests.
- Not verified: PIT (pitest) Maven config; whether Spring Boot 3.4 is still in OSS support in Dec 2026 (likely not, given 4.x is current); exact Testcontainers version in the Boot 3.4 BOM.
- jqwik's Anti-AI clause text itself was not read; only the site's one-line mention and the guide's summary.

## 3. Architecture tests: ArchUnit for Spring layering, Spring Modulith verification

### Takeaway
ArchUnit turns "controllers must not touch repositories" into a failing JUnit test. It is a computational sensor that is cheap enough for every local build and for a `Stop` hook. Böckeler names "ArchUnit module-boundary tests in a pre-commit hook" as her example of computational feedback. Spring Modulith's `ApplicationModules.of(App.class).verify()` adds module-level rules: no cycles, no access to internals, optional allowed dependencies.

### Cited Findings
- ArchUnit current version is 1.5.1, `com.tngtech.archunit:archunit-junit5:1.5.1`, test scope. The site's main example now targets JUnit 6, with the JUnit 5 artifact still available. — [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
- Layered architecture rule (official snippet):
  ```java
  layeredArchitecture()
      .consideringAllDependencies()
      .layer("Controller").definedBy("..controller..")
      .layer("Service").definedBy("..service..")
      .layer("Persistence").definedBy("..persistence..")
      .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
      .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")
      .whereLayer("Persistence").mayOnlyBeAccessedByLayers("Service")
  ```
  — [ArchUnit user guide §4.6](https://www.archunit.org/userguide/html/000_Index.html)
- JUnit 5 usage: `@AnalyzeClasses(packages = "com.myapp")` on the class, with `@ArchTest public static final ArchRule rule = ...` fields or `@ArchTest static void rule(JavaClasses classes)`. — [ArchUnit user guide §9.1.1](https://www.archunit.org/userguide/html/000_Index.html)
- Dependency rule form: `noClasses().that().resideInAPackage("..source..").should().dependOnClassesThat().resideInAPackage("..foo..")`. — [ArchUnit user guide §4.1](https://www.archunit.org/userguide/html/000_Index.html)
- `FreezingArchRule.freeze(rule)` records existing violations and fails only on new ones. This makes it possible to adopt rules in a codebase that already violates them. — [ArchUnit user guide §8.6.1](https://www.archunit.org/userguide/html/000_Index.html)
- `onionArchitecture().domainModels(..).domainServices(..).applicationServices(..).adapter("rest", ..)` exists for hexagonal/onion layouts. — [ArchUnit user guide §8.1.2](https://www.archunit.org/userguide/html/000_Index.html)
- Spring Modulith `verify()` checks three things:
  1. "The dependencies between modules have to form a directed acyclic graph".
  2. "All references to types that reside in application module internal packages are rejected".
  3. Optionally, only the dependencies declared in `@ApplicationModule(allowedDependencies = …)`.
  - `detectViolations().filter(...).throwIfPresent()` allows filtering.
  - `VerificationOptions.defaults().withAdditionalVerifications(JMoleculesArchitectureRules.ensureHexagonal(VerificationDepth.STRICT))` adds jMolecules rules.
  - Source: [Spring Modulith reference: Verification](https://docs.spring.io/spring-modulith/reference/verification.html)
- Böckeler, Apr 2026:
  - Harness table example: "ArchUnit module-boundary tests in a pre-commit hook" (computational feedback).
  - "Strongly typed languages, clear module boundaries, and opinionated frameworks make controls easier to build" ("harnessability").
  - Sensor messages work best when written for LLM consumption, e.g. linter messages that include fix instructions.
  - Source: [Harness engineering](https://martinfowler.com/articles/harness-engineering.html)

### Inferences
- Rules worth writing for a Spring Boot bot project:
  - `..controller..` must not depend on `..repository..`.
  - Classes annotated `@Entity` must not appear in controller method signatures (DTO/entity separation). Express this via `methods().that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class).should().notHaveRawReturnType(...)`, or a custom `ArchCondition`.
  - `@Repository` types are accessed only from `..service..`.
  - No `@Transactional` on controllers.
  - No field injection (`@Autowired` fields).
- Use `.because("...")` on each rule so the failure message tells the agent *why* and how to fix it. This applies Böckeler's "messages for LLM consumption" point; ArchUnit supports `because`, but I did not fetch the API page.
- Java 21 + Spring Boot 3.4 is a highly "harnessable" stack by Böckeler's criteria (strong types, an opinionated framework).

### Gaps
- No primary source found that measures how effective ArchUnit is specifically against AI-generated code. The link rests on Böckeler's framing plus inference.
- The ArchUnit JUnit 6 vs JUnit 5 compatibility with Spring Boot 3.4's JUnit version was not verified. Boot 3.4 ships JUnit 5, so use `archunit-junit5`.

## 4. Local pre-commit tooling for Java: pre-commit/git hooks, Spotless, gitleaks, Maven Enforcer

### Takeaway
There are two layers. The agent-loop layer (Claude Code hooks) runs on every edit and every stop. The git layer (pre-commit framework or plain git hooks) runs on every commit, whoever made it. Use Spotless for formatting (`spotless:check` binds to `verify` by default, and `ratchetFrom` limits enforcement to changed files) and gitleaks for secrets. Then repeat both in CI, because local hooks can be skipped (`SKIP=gitleaks`, `--no-verify`).

### Cited Findings
- gitleaks pre-commit config (README snippet):
  ```yaml
  repos:
    - repo: https://github.com/gitleaks/gitleaks
      rev: v8.24.2
      hooks:
        - id: gitleaks
  ```
  - A `gitleaks-docker` hook ID exists.
  - Skip with `SKIP=gitleaks git commit -m "..."`.
  - Scan modes are `git`, `dir` and `stdin`; `protect` was deprecated in v8.19.0.
  - v8.24.2 is the README's example and may not be the latest version.
  - Source: [gitleaks README](https://github.com/gitleaks/gitleaks)
- Spotless Maven plugin (latest shown 3.12.0):
  - Java steps: `<googleJavaFormat>` (style GOOGLE/AOSP) or `<palantirJavaFormat>`, `<removeUnusedImports/>`, `<importOrder/>`.
  - `spotless:check` fails the build on violations and `spotless:apply` fixes them.
  - `spotless:check` is "bound to the `verify` phase" by default.
  - `<ratchetFrom>origin/main</ratchetFrom>` enforces formatting only on files changed on the branch.
  - `spotless:install-git-pre-push-hook` installs a pre-push hook.
  - Source: [Spotless Maven README](https://github.com/diffplug/spotless/blob/main/plugin-maven/README.md)
- Anthropic recommends `onFailure: "block"` for security hooks: "For a hook that scans commits for secrets, say, you'd rather block the commit than let it through unscanned while the scanner is down." — [Best practices](https://code.claude.com/docs/en/best-practices)
- Böckeler's timing model:
  - Pre-commit / pre-integration: fast linters, fast tests, a basic review agent.
  - Post-integration: the same plus costlier checks (mutation testing, broader architecture review).
  - Continuous drift sensors and runtime feedback after that.
  - "keep quality left."
  - Source: [Harness engineering](https://martinfowler.com/articles/harness-engineering.html)

### Inferences
- A suggested local stack for this repo:
  1. A Claude `PostToolUse` hook runs `spotless:apply` on changed Java files.
  2. A Claude `Stop` hook runs `./mvnw -q verify` (compile, unit tests, ArchUnit, `spotless:check`).
  3. A git `pre-commit` hook (pre-commit framework) runs gitleaks, plus a fast `spotless:check`.
  4. CI repeats everything.
- `ratchetFrom origin/main` avoids a giant reformat diff when Spotless is introduced into existing code.
- Claude Code commits through Bash `git commit`, so git hooks also run on its commits. Anthropic's guidance not to skip hooks applies; a deny rule on `Bash(git commit --no-verify*)` is a cheap extra guard.

### Gaps
- **Maven Enforcer** (e.g. `requireJavaVersion` 21, `requireMavenVersion`, `dependencyConvergence`, `banDuplicatePomDependencyVersions`) was not researched in this pass. No source was fetched, so no snippet is given.
- The latest gitleaks version, and whether `gitleaks git --pre-commit --staged` is the current staged-scan syntax, were not confirmed (the README fetch didn't show it).
- No source was fetched for the pre-commit framework's Windows setup (`pip install pre-commit` / `pre-commit install`).

## 5. Spec-driven development with agents: spec-kit, Thoughtworks Radar, Böckeler/Fowler, harness & context engineering, critiques

### Takeaway
Spec-kit encodes quality gates as a constitution (nine articles, Test-First non-negotiable) plus "Phase -1 gates" in the plan template. Böckeler's Oct 2025 evaluation finds spec-driven development (SDD) useful as "spec-first", but criticises heavy markdown review, agents ignoring specs, and overkill for small changes. Her Apr 2026 "harness engineering" article reframes the problem: guides (feedforward: specs, AGENTS.md) are not enough without sensors (feedback: tests, ArchUnit, linters). The human steers by improving the harness every time an issue recurs.

### Cited Findings
- Spec-kit constitution articles:
  - I, Library-First.
  - II, CLI Interface.
  - III, Test-First ("NON-NEGOTIABLE").
  - IV–VI are project-defined, and `/speckit.analyze` checks them.
  - VII, Simplicity ("Maximum 3 projects" initially).
  - VIII, Anti-Abstraction ("Use framework features directly rather than wrapping them").
  - IX, Integration-First Testing.
  - Source: [spec-kit spec-driven.md](https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md)
- "Phase -1 gates" in plan.md: Simplicity Gate (≤3 projects, no future-proofing), Anti-Abstraction Gate (use the framework directly, a single model representation), Integration-First Gate (contracts defined, contract tests written). If a gate fails, the justification goes in "Complexity Tracking", and "the LLM cannot proceed without either passing the gates or documenting an approved exception". — [spec-kit spec-driven.md](https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md)
- Böckeler, "Understanding Spec-Driven-Development: Kiro, spec-kit, and Tessl" (15 Oct 2025):
  - She defines three levels: spec-first, spec-anchored and spec-as-source. Kiro and spec-kit are effectively spec-first; Tessl aims at spec-anchored/spec-as-source.
  - She distinguishes a spec from a "memory bank" (rules files, architecture docs).
  - Overkill: "the workflow was like using a sledgehammer to crack a nut".
  - Review burden: "I'd rather review code than all these markdown files".
  - Agents ignored instructions; spec-kit duplicated existing classes instead of recognizing them, and agents over-applied rules.
  - Spec-as-source parallels model-driven development (MDD): it risks combining "MDD's inflexibility with LLMs' non-determinism".
  - The German word "Verschlimmbesserung" (an attempted improvement that makes things worse).
  - Source: [martinfowler.com](https://martinfowler.com/articles/exploring-gen-ai/sdd-3-tools.html)
- Böckeler, "Harness engineering for coding agent users" (2 Apr 2026; a February 2026 memo preceded it):
  - "Agent = Model + Harness". The builder harness is built into the agent; the user harness is the user's own outer harness.
  - Guides (feedforward) vs sensors (feedback): "Feedback alone yields an agent that repeats mistakes. Feedforward alone yields rules that are never checked" (summary wording).
  - Computational controls (tests, linters, type checkers, structural analysis) vs inferential ones (AI review, LLM-as-judge, conventions in AGENTS.md or skills).
  - Regulation categories: maintainability (easiest), architecture fitness, behaviour (hardest).
  - "Correctness is outside any sensor's remit if the human didn't clearly specify what they wanted in the first place."
  - A sensor that never fires may mean high quality or weak detection, so harness coverage itself needs evaluating.
  - Building the harness is "an ongoing engineering practice, not a one-time configuration".
  - Source: [martinfowler.com](https://martinfowler.com/articles/harness-engineering.html)
- Related Böckeler material: the earlier memo is [Harness Engineering – first thoughts](https://www.martinfowler.com/articles/exploring-gen-ai/harness-engineering-memo.html), and the interview is [SE Radio 730 (Jul 2026)](https://se-radio.net/2026/07/se-radio-730-birgitta-boeckeler-on-harness-engineering-for-ai-agents/). Neither was fetched.
- Thoughtworks Radar:
  - Its "curated shared instructions" technique recommends committing instruction files such as AGENTS.md to the repo, calling AGENTS.md essentially "a README for agents".
  - "Complacency with AI-generated code" is on Hold (see section 2).
  - A Thoughtworks essay (Nov 2025, republished by MIT Technology Review) says SDD "appears to have some traction" but raises open questions.
  - I did not find a dedicated SDD Radar blip in the search results.
  - Sources (search-result summaries): [Thoughtworks Radar: complacency](https://www.thoughtworks.com/radar/techniques/complacency-with-ai-generated-code); [Thoughtworks: vibe coding to context engineering 2025](https://www.thoughtworks.com/insights/blog/machine-learning-and-ai/vibe-coding-context-engineering-2025-software-development); [MIT Technology Review](https://www.technologyreview.com/2025/11/05/1127477/from-vibe-coding-to-context-engineering-2025-in-software-development/)
- Anthropic's own spec flow: interview → SPEC.md → fresh session to build → a reviewer subagent checks the diff against SPEC.md, "report gaps that affect correctness and skip style". — [Best practices](https://code.claude.com/docs/en/best-practices)

### Inferences
- Map spec-kit onto Böckeler's model:
  - Guides (feedforward): constitution, spec.md, plan.md, AGENTS.md.
  - Sensors (feedback): tests, ArchUnit, Spotless, the Stop hook.
  - The project's spec-kit setup is guide-heavy, so the highest-leverage additions are sensors.
- spec-kit's Phase -1 gates and the constitution are inferential: an LLM checks them. Make the gates that matter computational. For example, "contract tests written" becomes "the test exists and fails before implementation". Article VIII becomes an ArchUnit rule.
- Böckeler's "overkill for small problems" critique suggests a lighter path for small fixes: a failing test plus the fix, without a full spec.md/plan.md/tasks.md cycle.

### Gaps
- Not checked: whether the Thoughtworks Radar (Vol. 33/34, 2025–2026) now has a dedicated blip for "spec-driven development" or "AGENTS.md", and which ring.
- Kiro and Tessl's current (late 2026) state was not checked beyond Böckeler's Oct 2025 snapshot, which said Tessl was in private beta.
- spec-kit's current constitution *template* wording may differ from `spec-driven.md`. Community sources show it as a placeholder template that projects fill in.

## 6. Human review practices: small PRs, reviewing diffs, trust-but-verify, keeping the human's understanding

### Takeaway
All the primary sources converge on this: the human remains the accountable reviewer and the one who closes the loop. Keep changes small, demand evidence such as command output, review with a fresh context, watch for automation bias and review fatigue, and keep the final merge decision human. For a learner, Böckeler's point that humans supply "accountability, taste, organisational memory" matters more, not less.

### Cited Findings
- "Who has the last word": deterministically, "Branch protection, a person who approves the merge". Unattended runs should end with "a person approving the merge, the deploy, or anything else you can't take back". — [Best practices](https://code.claude.com/docs/en/best-practices)
- Manual approval of everything leads to approval fatigue: "after the tenth prompt you start approving without reading". — [Best practices](https://code.claude.com/docs/en/best-practices)
- "Watch the first minute, press `Esc` the moment Claude drifts." — [Best practices](https://code.claude.com/docs/en/best-practices)
- Thoughtworks names automation bias, sunk-cost fallacy, anchoring bias and review fatigue as risks. It says agents produce larger change sets that are harder to review, and it puts vibe coding for production code on Hold. — [Thoughtworks Radar](https://www.thoughtworks.com/radar/techniques/complacency-with-ai-generated-code)
- Böckeler:
  - Humans bring "accountability, taste, organisational memory, and knowledge of which conventions matter".
  - "A good harness should not necessarily aim to fully eliminate human input" but direct it to where it matters most.
  - Sensors don't reliably catch misdiagnosis, over-engineering, unnecessary features or misread instructions, so human review targets exactly those.
  - Source: [Harness engineering](https://martinfowler.com/articles/harness-engineering.html)
- Böckeler on SDD review load: "I'd rather review code than all these markdown files." — [SDD tools](https://martinfowler.com/articles/exploring-gen-ai/sdd-3-tools.html)
- Beck's approach (secondary summary): keep steps small and watch for signs of "cheating" (disabled or deleted tests, unrequested functionality, loops). — [kentbeck.com summary](https://kentbeck.com/summaries/genie-wants-to-leap/)

### Inferences
- Practical review checklist for a solo learner:
  1. Read the test diff before the production diff.
  2. Reject any PR that deletes or `@Disabled`s tests without a written reason.
  3. Ask Claude to explain the change in your own words, then check the code yourself.
  4. Prefer one task from tasks.md per commit or PR.
  5. Use a read-only reviewer subagent against spec.md, with "skip style".
- The user's existing skills (`revisa-meu-codigo`, `code-and-audit`) match the "human writes or audits, agent reviews" split, which preserves understanding. This matches Böckeler's point that human input should be directed, not eliminated.

### Gaps
- No quantitative source (e.g. DORA 2025 AI report, GitClear) was fetched on PR size or defect rates for AI-generated code. These would strengthen the "small PRs" argument but are not cited here.
- No primary source specific to "learning while using AI agents" (skill atrophy) was fetched in this pass.
