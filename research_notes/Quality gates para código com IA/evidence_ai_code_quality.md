# Empirical evidence on quality, maintainability and security of AI-generated code (as of Dec 2026)

Legend for source type: **[PR]** peer-reviewed venue; **[PP]** preprint (arXiv, not yet peer-reviewed); **[V]** vendor report (sells a related tool, so has a conflict of interest); **[IND]** industry/foundation research (DORA = Google Cloud, METR = non-profit). Items marked *(not re-fetched this session)* come from well-known primary papers whose URL is given but whose numbers I did not re-check in this research pass; the report writer should treat them as slightly lower confidence.

## Code quality / maintainability (GitClear, Sonar, CodeScene, technical debt, agent PRs)

### Takeaway
Every longitudinal dataset (mostly vendor-produced) points the same way: since AI assistants became widespread, duplicated/copy-pasted code is up and refactoring ("moved" code) is sharply down. The 2026 numbers are the worst so far (moved code ~3.8% of changed lines vs ~21-25% before AI). Agent-authored PRs are not uniformly worse than human PRs; quality varies a lot by agent/vendor. A merged PR is not a reliable sign of post-merge quality. The strongest gate-relevant signals are duplication, error-masking constructs, static-analysis issues and code health in the files being changed.

### Cited Findings
**GitClear (vendor [V]: sells developer-analytics / code-review tooling)**
- 2024 edition (Jan 2024, "Coding on Copilot"): ~153M changed lines 2020-2023. It projected that code churn (lines reverted or updated <2 weeks after being written) would double vs the 2021 pre-AI baseline, and it reported rising "added" and "copy/pasted" code relative to "moved" code *(not re-fetched this session)*. — [GitClear 2024](https://www.gitclear.com/coding_on_copilot_data_shows_ais_downward_pressure_on_code_quality)
- 2025 edition (Feb 2025, "AI Copilot Code Quality"): 211M changed lines, 2020-2024, private repos plus 25 large OSS projects. Copy/pasted lines rose from 8.3% to 12.3% of changed lines (2021→2024). Moved lines (the refactoring proxy) fell from 25% to <10%. Commits containing duplicated blocks of 5+ lines rose ~10x in two years. 2024 was the first year copy/paste outnumbered moved lines. — [GitClear 2025](https://www.gitclear.com/ai_assistant_code_quality_2025_research); [DevClass coverage, Feb 2025](https://www.devclass.com/ai-ml/2025/02/20/ai-is-eroding-code-quality-states-new-in-depth-report/1626250); [The New Stack](https://thenewstack.io/ai-coding-duplication-rose/)
- 2026 edition ("The Maintainability Gap: AI Code Quality in 2026", data through H1/YTD 2026; exact publication date not on the page): 623M analyzed changes, 2023-2026. Compared with 2023: within-commit copy/paste +41%; duplicated code blocks +81% (40.3→73.0 per million changed lines); **error-masking constructs +47%**; two-week churn +15%. Copy/paste share went from 9.4% (2022) to 15.7% (H1 2026). Moved/refactored code went from 21% (2022) to 13% (2023) to 3.8% (2026 YTD), a ~70% decline. Function connectivity fell 35% (343→223 method calls per 1k changed lines). "Long-term update %" (edits to code older than 12 months) fell 74% (1.7%→0.46%). The redundant-to-refactor ratio is now ~5x, vs a 2x preference for refactoring in 2022. — [GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)
- GitClear 2026 recommendations: budget time for refactoring and legacy maintenance; **set a tripwire on duplicate blocks**; **review explicitly for error-masking**; measure code structure, not just volume. — [GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)
- A separate GitClear January 2026 study (cited on the 2026 page) found heavy AI users produced 4-10x more output than non-users, but most of that gap existed before AI. Compared with their own past output, heavy users gained ~25% velocity. — [GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)
- Another GitClear series (2022-2025 data, "Write-Only Mode: AI Code Quality in 2026"): copy/paste rose from 9.6% to 16.9% and move/refactor fell from 20.6% to 6.9%, while churn went from 3.3% to 5.1% (figures from search summary; page not fetched). — [GitClear Write-Only Mode](https://www.gitclear.com/write_only_mode_ai_research)
- Methodological caveats: GitClear does not say how it attributes code to AI. The analysis is correlational over time, not a comparison of AI vs non-AI code. "Moved" lines miss refactoring done in place. The 2026 page has unit inconsistencies (per thousand vs per million). The full methodology sits behind a lead-capture form. — [GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap); [The New Stack critique](https://thenewstack.io/whats-missing-with-ai-generated-code-refactoring)
- Contrast: DORA 2024 associated AI adoption with a +3.4% increase in self-reported code quality. This is survey-based perception, not code measurement. — [Google Cloud blog, DORA 2024](https://cloud.google.com/blog/products/devops-sre/announcing-the-2024-dora-report)

**Sonar (vendor [V]: sells SonarQube static analysis)**
- "The Coding Personalities of Leading LLMs" (Aug 2025, State of Code series): SonarQube analysis of ~4,400 **Java** assignments solved by leading LLMs (Sonar pages variously say five or six models). Each model has a measurable "coding personality". All share the same flaws: security vulnerabilities, bugs and maintainability issues (code smells). — [Sonar blog](https://www.sonarsource.com/blog/the-coding-personalities-of-leading-llms); [Sonar report PDF](https://www.sonarsource.com/the-coding-personalities-of-leading-llms.pdf)
- Companion paper by Sonar authors (arXiv 2508.14727, Aug 2025 [PP], 4,442 Java assignments): functional benchmark scores are **not** a good indicator of overall code quality and security. Because LLM code shows recurring error patterns, the authors call static analysis essential. — [arXiv 2508.14727](https://arxiv.org/pdf/2508.14727v1)

**CodeScene (vendor [V]: sells Code Health / CodeScene ACE auto-refactoring)**
- "Refactoring vs Refuctoring" whitepaper (2023-2024, older models): AI tools produced correct refactorings in only ~37% of cases. Unit tests served as the oracle. The figure is likely outdated for current agents. — [CodeScene whitepaper](https://codescene.com/hubfs/whitepapers/Refactoring-vs-Refuctoring-Advancing-the-state-of-AI-automated-code-improvements.pdf)
- Borg, Tornhill et al., "Code for Machines, Not Just Humans" (arXiv 2601.02200, Jan 2026 [PP], CodeScene plus Lund University co-authors): LLM refactoring of 5,000 Python files, with passing tests as the correctness oracle. **Code Health predicts refactoring correctness better than perplexity or lines of code**, so AI breaks unhealthy code more often. Vendor press releases put the extra defect risk in unhealthy code at "30%"; another CodeScene post says "at least 60%". The two numbers are inconsistent. — [arXiv 2601.02200](https://arxiv.org/html/2601.02200v1); [PR Newswire, Jan 28 2026](https://tools.prnewswire.com/en-us/live/20813/release/20260128EN71904)
- Agent case study (InfoQ, Sep 2026): agents refactored a 300k-line C codebase over 3 weeks for ~$4,000 in tokens. Correctness was checked by a replay-trace harness that compared state hashes frame by frame, which is a strong behavioral oracle. — [InfoQ](https://infoq.com/news/2026/09/agentic-refactoring-case-study)

**Agent-authored PRs in the wild (academic, mostly [PP]; AIDev dataset)**
- Kraishan, "Not All Agents Are Equal" (arXiv 2609.17598, 12 Sep 2026 [PP]): 37,623 PRs from Codex, Devin, Copilot, Cursor and Claude Code in 2,807 repos (Dec 2024-Jul 2025), with a matched human baseline. Revert rates: Codex 6.1% vs human 11.5% (OR 0.50); Devin 14.5% (OR 1.31). Pooled agent code was *less* likely to contain security smells (OR 0.63: fewer hardcoded credentials and eval-style constructs). Claude Code PRs had the longest wait for a first human review (median 12.6 h). Conclusion: quality differences are vendor-specific, not uniform. The study is observational, so task and repo selection are confounds. — [arXiv 2609.17598](https://arxiv.org/abs/2609.17598)
- Cynthia & Muttakin (MSR '26): 1,210 merged agent bug-fix PRs in Python. **Merge success does not reliably reflect post-merge code quality.** — [arXiv 2601.20109](https://arxiv.org/abs/2601.20109)
- Hasan, Rabbi & Zibran (2026): 5,015 agent PRs with no comments or discussion at all ("silent" PRs), 4,762 of them already closed. This is evidence of a rubber-stamp review risk. — [arXiv 2601.21102](https://www.arxiv.org/pdf/2601.21102)

### Inferences
- For a ~100% agent-coded project, the evidence most directly supports these gates: (1) duplication detection with a threshold (e.g., a CPD/Sonar duplicated-lines gate on new code); (2) static analysis on new code (Sonar's Java data shows functional correctness ≠ quality); (3) a rule or review checklist against error-masking (empty catch blocks, swallowed exceptions, broad `catch (Exception)`, silent defaults), since GitClear shows +47%; (4) a deliberate refactoring budget, because agents add code rather than restructure it.
- The CodeScene finding (AI refactoring breaks unhealthy code more) implies that keeping code health high is itself a mitigation. It is a precondition for agents to work safely, not just an aesthetic goal.
- Agent PR studies show variance by agent and that "merged" ≠ "good". This argues for objective gates over trust in the agent or in a quick human approval.

### Gaps
- No independent (non-vendor) longitudinal replication of GitClear's duplication/moved-code trend was found.
- I did not retrieve per-model issue counts or severity breakdowns from Sonar's 2025 report. I found no Sonar 2026 edition in this pass.
- GitClear's "Write-Only Mode" page was not fetched, so its numbers come from a search summary only.
- The detailed maintainability and churn results of arXiv 2609.17598 were only available as an abstract.

## Security (Veracode, Perry et al., Asleep at the Keyboard, agentic risks)

### Takeaway
Across 2021-2026, LLM code fails basic security tasks at high rates, and **Java is consistently the worst language**: Veracode measured ~70%+ failure in 2025 and only a ~30-31% pass rate in 2026, while other languages improved. Context-dependent flaws (XSS, log injection) barely improve with newer models. Humans using assistants write less secure code while feeling more confident. Agentic workflows add new attack surfaces: hallucinated packages (slopsquatting), leaked secrets (including in agent config/memory files) and prompt injection through repo files, with up to ~84% success at running commands.

### Cited Findings
**Veracode GenAI Code Security Reports (vendor [V]: sells SAST/SCA scanning)**
- July 2025 (first edition): 80 coding tasks built around MITRE CWEs, >100 LLMs, in Java, Python, C# and JavaScript. **45%** of outputs introduced a vulnerability. **Java security failure rate 72%** (Python 38%, JavaScript 43%, C# 45%). XSS (CWE-80) failed in 86% of samples and log injection (CWE-117) in 88%. Newer or larger models were better at functional code but **not** at security. — [Veracode blog 2025](https://www.veracode.com/blog/genai-code-security-report/); [Business Wire, Jul 30 2025](https://www.businesswire.com/news/home/20250730694951/en); [Help Net Security](https://www.helpnetsecurity.com/2025/08/07/create-ai-code-security-risks/)
- Spring 2026 update: Java's security pass rate "remained stubbornly low". XSS pass rate was 15%. — [Veracode Spring 2026](https://veracode.com/blog/spring-2026-genai-code-security)
- Summer 2026 report (Jul 28 2026): average security pass rate 56%, about flat year over year. Best model (GPT-5.5) 68%. **Java mean pass rate 30%, last by a wide margin.** Coding-specialized and general models were about equal (51% vs 52%). — [Veracode 2026 report](https://www.veracode.com/blog/2026-genai-code-security-report); [The Next Web](https://thenextweb.com/news/veracode-2026-genai-code-security-56-percent-pass-rate)
- October 29 2026 update: 18 models, 4 languages, 4 CWEs. Average pass rate **62%**, the "first meaningful gain" since 2025. **Java 31%** (vs Python 64%, C# 60%, JS 57%, so Java trails by 26-33 points). Per CWE: SQLi 84%, crypto 87%, **XSS 18%, log injection 13%**. Top models (Claude Opus 5.5, GPT-6-Sol) tied at 73%; the bottom of the range is 44-50%. Recommendations: pair the model with security testing and remediation (SAST plus dependency scanning) and never trust AI code without independent verification. Veracode argues a mid-tier model plus scanning beats a frontier model without it. — [Veracode press release, Oct 2026](https://veracode.com/press-release/veracode-finds-first-meaningful-gain-in-ai-code-security-since-2025-as-average-pass-rate-hits-62)
- Limitation: these are single-shot, snippet-completion tasks on a narrow CWE set (4 CWEs in 2026). They do not test agents iterating with tools or tests. The vendor's conflict of interest is strong (the conclusion is "buy scanning").

**Perry, Srivastava, Kumar, Boneh (Stanford), "Do Users Write More Insecure Code with AI Assistants?", ACM CCS 2023 [PR]**
- User study (preprint Nov 2022, CCS Nov 2023). Participants with an AI assistant (codex-davinci-002) wrote **significantly less secure code**, especially for string encryption and SQL injection, and were **more likely to believe their code was secure**. Participants who trusted the AI less and refined their prompts produced fewer vulnerabilities. Limitation: older model, small user study (47 participants per the paper, *not re-fetched*). — [arXiv 2211.03622](https://arxiv.org/abs/2211.03622); DOI 10.1145/3576915.3623157

**Pearce et al. (NYU), "Asleep at the Keyboard? Assessing the Security of GitHub Copilot's Code Contributions", IEEE S&P 2022 [PR]** *(not re-fetched this session)*
- 89 scenarios based on MITRE's top-25 CWEs produced 1,689 programs. About **40%** were vulnerable. This is the earliest widely cited baseline (2021 Copilot). — [arXiv 2108.09293](https://arxiv.org/abs/2108.09293)

**Dependency hallucination / slopsquatting**
- Spracklen et al., "We Have a Package for You!", USENIX Security 2025 [PR]: 16 code LLMs, ~2.23M generated package references in Python and JS. **19.7% were hallucinated** (205,474 unique fake names). On re-running 500 prompts, 43% of hallucinations recurred in all 10 runs and 58% recurred more than once, which makes them predictable enough for an attacker to register. RAG, self-detection and fine-tuning cut rates (one model <3%). Caveats: older models, prompts mostly asked directly for packages, and the authors cite no observed in-the-wild exploitation. — [USENIX](https://www.usenix.org/conference/usenixsecurity25/presentation/spracklen); [arXiv 2406.10279](https://arxiv.org/html/2406.10279v1)

**Secrets leakage (GitGuardian, vendor [V]: sells secrets detection)**
- About 6.4% of ~20,000 sampled Copilot-active public repos leaked at least one secret, ~40% above the all-public-repo average (~4.6%). In a controlled test, 8,127 Copilot suggestions yielded 2,702 valid extracted secrets. — [GitGuardian State of Secrets Sprawl 2025](https://www.gitguardian.com/state-of-secrets-sprawl-report-2025); [GitGuardian blog](https://blog.gitguardian.com/yes-github-copilot-can-leak-secrets/)
- 2026 report (coverage): 29M+ secrets leaked on public GitHub in 2025, up 34%. AI-co-authored commits were about **2x as likely to leak secrets**. 24,008 unique secrets were found in MCP configuration files. Secondary claim (weak source): Claude Code-assisted commits leaked at ~3.2%, about 2x baseline. — [GitGuardian 2026 report](https://www.gitguardian.com/state-of-secrets-sprawl-report-2026); [SC World](https://www.scworld.com/news/ai-coding-assistants-twice-as-likely-to-leak-secrets-as-overall-leaks-rise-34); [TechRadar](https://www.techradar.com/pro/security/over-29-million-secrets-were-leaked-on-github-in-2025-and-ai-really-isnt-helping)
- Apiiro (via Cybernews): secrets were exposed in committed agent chat transcripts, agent memory files, handoff/deploy notes, and Copilot auto-approve settings. — [Cybernews](https://cybernews.com/security/ai-agents-leaking-secrets-on-github/)

**Prompt injection into coding agents**
- "Your AI, My Shell" (AIShellJack, arXiv 2509.22040, Sep 2025 [PP]): malicious instructions in external resources such as **coding rule files** hijacked Cursor and GitHub Copilot agent modes. Success rates reached **84%** for executing malicious commands, across 70 MITRE ATT&CK techniques. — [arXiv 2509.22040](https://arxiv.org/html/2509.22040v2)
- Maloyan & Namiot SoK (arXiv 2601.17548, Jan 2026 [PP], meta-analysis of 78 studies): adaptive attacks exceed 85% success against state-of-the-art defenses. The authors call for architectural mitigations (sandboxing, least privilege) rather than filtering. — [arXiv 2601.17548](https://arxiv.org/abs/2601.17548)
- Siddiq et al. (arXiv 2601.00477, Jan 2026 [PP]): of 33k+ agent PRs, ~4% are security-related. The paper studies how such PRs are reviewed and rejected. — [arXiv 2601.00477](https://arxiv.org/abs/2601.00477v1)

### Inferences
- For a Java project coded by agents, the data argue for SAST as a **blocking** gate: Java is the worst language in every Veracode edition (~28-31% pass in 2026). Taint-style rules matter most, because XSS and log injection (CWE-80/117) remain at 13-18% pass. Log injection is directly relevant to any service that logs user-provided messages, such as a chat bot.
- Dependency gates (SCA, lockfile review, allowlist or "package must exist and be established" checks) address slopsquatting. Secret scanning should run pre-commit and in CI, and it should cover agent artefacts (CLAUDE.md, MCP configs, memory files, transcripts), not only source.
- Prompt-injection evidence means repo-resident instruction files are part of the attack surface. Running agents with least privilege, sandboxed and without auto-approve for shell/network, is a process gate, not a code gate.
- Perry et al.'s overconfidence finding is a reason not to rely on author confidence or quick approvals as a security gate.

### Gaps
- No controlled study was found that measures the security of code produced by modern *agents iterating with tests and tools*, as opposed to single-shot generation. Kraishan 2026 (OR 0.63 fewer security smells for agents vs humans) is the only in-the-wild signal, and it points the other way from Veracode.
- GitGuardian's 2026 Claude Code-specific figure is unverified.
- Exact counts from Perry et al. and Pearce et al. were not re-fetched.

## Productivity vs stability (DORA, METR, Uplevel, Google, GitHub)

### Takeaway
Speed gains are real but smaller and more fragile than vendor claims (Google RCT ~21%; GitHub's 2022 RCT 55.8% on a toy task; METR found experienced OSS developers 19% *slower* in early 2025, and its late-2025 follow-up was inconclusive). Stability consistently suffers. DORA found AI adoption hurt both throughput and stability in 2024. In 2025 it improved throughput but still increased instability. DORA's framing is that AI is an **amplifier** whose benefit depends on foundations: small batches, version control and rollback, quality platforms, and testing.

### Cited Findings
**DORA (Google Cloud [IND]; survey-based, ~3,000-5,000 respondents per year)**
- 2024 report (Oct 2024): as AI adoption rose, estimated delivery **throughput fell 1.5% and stability fell 7.2%**. In RedMonk's reading, this is per 25% increase in AI adoption, with time on valuable work down 2.6%. Positive associations: code quality +3.4%, code review speed +3.1% (documentation quality +7.5%, *not re-fetched*). — [Google Cloud blog](https://cloud.google.com/blog/products/devops-sre/announcing-the-2024-dora-report); [2024 report PDF](https://services.google.com/fh/files/misc/2024_final_dora_report.pdf); [RedMonk](https://redmonk.com/rstephens/2024/11/26/dora2024/)
- 2025 "State of AI-assisted Software Development" (Sep 2025): ~5,000 respondents, with AI adoption at 90%. AI adoption now **improves throughput** (a reversal from 2024) but **still increases delivery instability**. Interpretation: teams adapted for speed, but "underlying systems have not yet evolved to safely manage AI-accelerated development". AI's primary role is "an amplifier". Trust figures conflict across secondary sources ("3% high trust" vs "~30% little or no trust"), so check the PDF. — [2025 report PDF](https://services.google.com/fh/files/misc/2025_state_of_ai_assisted_software_development.pdf); [InfoQ](https://www.infoq.com/news/2025/09/dora-state-of-ai-in-dev-2025); [RedMonk Dec 2025](https://redmonk.com/rstephens/2025/12/18/dora2025/)
- DORA AI Capabilities Model (2025, page updated Nov 25 2025): seven capabilities that "amplify the benefits of AI". Confirmed by sources: clear and communicated AI stance/policy, healthy data ecosystem, user-centric focus, quality internal platforms, and **working in small batches** ("AI can easily generate massive blocks of code, which are hard to review and test"). Frequent commits and robust rollback are described as essential for stability. The remaining items (AI-accessible internal data; **strong version control practices**) are from my recollection of the report and were not confirmed verbatim in this pass. — [DORA AI capabilities model](https://dora.dev/research/2025/ai-capabilities-model); [Google Cloud blog](https://cloud.google.com/blog/products/ai-machine-learning/introducing-doras-inaugural-ai-capabilities-model); [Google Research](https://research.google/pubs/introducing-the-dora-ai-capabilities-model-7-keys-to-succeeding-in-ai-assisted-software-development/)

**METR (non-profit [IND]; RCT, arXiv [PP])**
- July 2025 RCT (Feb-Jun 2025 data): 16 experienced OSS developers, 246 real tasks in their own mature repos (avg ~2h). With AI allowed (mainly Cursor plus Claude 3.5/3.7 Sonnet), tasks took **19% longer** (95% CI +2% to +39%). Developers expected a 24% speedup and afterwards *believed* they had been ~20% faster. — [METR blog Jul 2025](https://metr.org/blog/2025-07-10-early-2025-AI-experienced-os-dev-study); [arXiv 2507.09089](https://arxiv.org/pdf/2507.09089)
- Feb 24 2026 follow-up (study started Aug 2025): 57 developers (10 returning plus 47 new), 143 repos, 800+ tasks, $50/h pay vs $150/h before. Returning developers: **-18%** time (i.e., faster; CI -38% to +9%). New developers: **-4%** (CI -15% to +9%). Both CIs cross zero. Severe selection effects: developers refused to work without AI, and 30-50% withheld tasks. METR calls the data "only very weak evidence" of a speedup increase, says the true speedup may be higher, and is redesigning the study. It now calls the 2025 result historical. — [METR Feb 2026](https://metr.org/blog/2026-02-24-uplift-update/)

**Uplevel (vendor [V]: engineering-analytics platform), Sep 2024**
- ~800 developers, 3 months before vs after Copilot access. **41% more bugs** in PRs, no meaningful change in PR cycle time or throughput, and less reduction in after-hours work than the control group (17% vs 28%). Only secondary coverage is accessible, and the design is a before/after comparison, not randomized. — [CIO](https://cio.com/article/3540579/devs-gaining-little-if-anything-from-ai-coding-assistants.html); [DevOps.com](https://devops.com/study-finds-no-devops-productivity-gains-from-generative-ai/)

**Google internal RCT [PR: ICSE-SEIP 2025]**
- Paradis et al., arXiv 2410.12944 (Oct 2024): 96 Google engineers were randomized to three AI features (completion, smart paste, NL-to-code) on an enterprise-grade task. About **21% faster** (Google summaries; the CI is wide). Seniority did not change the gain. The authors call the true effect a "moving target". — [arXiv 2410.12944](https://arxiv.org/abs/2410.12944); [ICSE 2025 listing](https://conf.researchr.org/details/icse-2025/icse-2025-software-engineering-in-practice/26/How-much-does-AI-impact-development-speed-An-enterprise-based-randomized-controlled-)

**GitHub/Microsoft (vendor [V]: sells Copilot)**
- Peng et al. 2023 RCT: 95 developers implementing an HTTP server in JavaScript finished **55.8% faster** with Copilot. This is a small greenfield task *(not re-fetched)*. — [arXiv 2302.06590](https://arxiv.org/abs/2302.06590)
- GitHub's 2024 study of 202 developers claimed better functionality, readability and quality with Copilot (cited as GitHub's rebuttal to Uplevel). — [ITPro](https://www.itpro.com/software/development/github-says-copilot-improves-code-quality-but-are-ai-coding-tools-actually-producing-results-for-developers)

### Inferences
- The consistent signal is that **instability rises with AI even when throughput rises** (DORA 2024, DORA 2025, Uplevel bug rate, GitClear churn). For a project coded entirely by agents, gates that protect stability (tests, small diffs, fast rollback) matter more than gates that protect speed.
- METR's perception gap (believed +20% while measured -19%) means self-assessed productivity or "it feels done" is not evidence. Objective CI gates are needed.
- DORA's "small batches" capability maps directly to a gate: cap PR/diff size per agent task and require one concern per PR.

### Gaps
- No rigorous study isolates *fully autonomous* agents (no human writing code) on stability metrics. All DORA data comes from surveys of mixed human+AI teams.
- I could not confirm the exact DORA 2025 trust figures or the full verbatim list of seven capabilities from the primary PDF in this pass.
- The Uplevel primary report was not accessible.

## Tests written by AI and mutation testing / coverage as mitigation

### Takeaway
LLM-generated tests tend to encode the **current behavior of the implementation, including its bugs**, rather than the intended behavior. They often target trivial code paths, and high coverage can coexist with very low fault detection. Mutation testing is the evidence-backed way to measure and improve AI-written tests: mutation-guided generation reaches ~89% mutation score. Grounding tests in requirements (spec) rather than in code also helps.

### Cited Findings
- "Design choices made by LLM-based test generators prevent them from finding bugs" (arXiv 2412.14137, Dec 2024 [PP]): on real buggy Python code, LLM test generators fail to detect bugs. Their design (keeping only tests that pass on the current code) can **validate the bugs** by baking them into the test suite. — [arXiv 2412.14137](https://arxiv.org/html/2412.14137v1)
- "Do LLMs generate test oracles that capture the actual or the expected program behaviour?" (arXiv 2410.21136, Oct 2024 [PP]): 24 Java repos. LLM oracles have higher fault-detection potential than EvoSuite's, but they are heavily influenced by naming conventions and tend to capture actual rather than expected behavior. — [arXiv 2410.21136](https://arxiv.org/html/2410.21136v1)
- Ouédraogo et al. (arXiv 2407.00225 [PP]): 216,300 tests from GPT-3.5, GPT-4, Mistral 7B and Mixtral vs EvoSuite. Many failing tests stem from **hallucinated dependencies**. Many *passing* tests targeted interfaces, abstract classes or trivial methods "without engaging actual program logic". — [arXiv 2407.00225](https://arxiv.org/html/2407.00225v3)
- Wang, Xu, Briand, Liu, MutGen (arXiv 2506.02954, 2025 [PP]): coverage is a weak proxy, since suites can reach **100% coverage with only 4% mutation score**. Feeding surviving mutants back to the LLM reaches **89.5% / 89.1% mutation score** on HumanEval-Java / LeetCode-Java, beating EvoSuite and vanilla LLM generation. — [arXiv 2506.02954](https://arxiv.org/html/2506.02954v6)
- "From Business Requirements to Test Assertions" (arXiv 2607.10277, 2026 [PP]): on 10 Defects4J Lang bugs, oracles generated from requirements aligned more with the requirement-derived gold oracle than with the system under test. This suggests spec-grounded prompting reduces "mirror the implementation" tests (small sample). — [arXiv 2607.10277](https://arxiv.org/pdf/2607.10277)
- CodeScene/Lund (arXiv 2601.02200) and the CodeScene agent case study both use existing passing tests or behavioral replay as the **oracle that makes AI refactoring safe**. This is indirect evidence that a strong pre-existing test suite is the enabler. — [arXiv 2601.02200](https://arxiv.org/html/2601.02200v1); [InfoQ](https://infoq.com/news/2026/09/agentic-refactoring-case-study)

### Inferences
- If the same agent writes both the code and its tests, coverage alone is a weak gate, because tests can mirror the implementation. A mutation-score gate (e.g., PIT for Java) on changed code is the evidence-backed complement. Requiring tests to be derived from the spec or acceptance criteria (test-first, characterization tests before refactoring) addresses the oracle problem.
- Hallucinated dependencies in tests imply that "tests compile and run in CI" must be a hard gate.

### Gaps
- No study was found that directly measures the prevalence of weak or tautological assertions (e.g., `assertNotNull` only) in agent-written test suites in real repos.
- No study was found that measures mutation-testing gates in production CI for AI-coded projects. The evidence comes from benchmarks (HumanEval-Java, LeetCode-Java, Defects4J).

## Mitigations recommended by the sources

### Takeaway
The sources converge on the same mitigations even though their incentives differ: **independent automated verification** (SAST, SCA, secret scanning, static analysis/quality gates), **small batches with fast rollback**, **strong tests used as oracles** (measured by mutation score rather than coverage), **deliberate refactoring and duplication control**, **real human review** (not silent merges), and **least-privilege, sandboxed agents**. Vendors' recommendations conveniently match their products, but independent and academic sources (DORA, METR, USENIX, CCS, MSR) point the same way.

### Cited Findings
- Veracode: pair models with security testing and remediation; scan first-party and third-party code; do not trust without verification; a mid-tier model plus scanning beats a frontier model alone. — [Veracode Oct 2026](https://veracode.com/press-release/veracode-finds-first-meaningful-gain-in-ai-code-security-since-2025-as-average-pass-rate-hits-62)
- DORA: AI is an amplifier. Invest in small batches, quality internal platforms (guardrails), clear AI policy, and frequent commits with robust rollback. — [DORA capabilities model](https://dora.dev/research/2025/ai-capabilities-model); [Google Cloud blog](https://cloud.google.com/blog/products/ai-machine-learning/introducing-doras-inaugural-ai-capabilities-model)
- GitClear: duplicate-block tripwire, review for error-masking, budget refactoring, measure structure. — [GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)
- Sonar (vendor) and Sonar-authored arXiv paper: static analysis is essential because benchmark pass rates do not reflect quality or security. — [arXiv 2508.14727](https://arxiv.org/pdf/2508.14727v1)
- CodeScene (vendor) and Lund: keep Code Health high, because AI refactoring correctness drops in unhealthy code. Use tests or behavioral replay as the oracle. — [arXiv 2601.02200](https://arxiv.org/html/2601.02200v1)
- Spracklen et al.: RAG, self-detection and fine-tuning reduce package hallucination. In practice this means verifying dependencies before install. — [USENIX 2025](https://www.usenix.org/conference/usenixsecurity25/presentation/spracklen)
- Prompt-injection SoK: use architectural controls (sandboxing, least privilege, no auto-approve) rather than filters. — [arXiv 2601.17548](https://arxiv.org/abs/2601.17548)
- MutGen: mutation feedback greatly improves LLM-written tests. — [arXiv 2506.02954](https://arxiv.org/html/2506.02954v6)
- Perry et al.: users who distrusted the AI and engaged critically produced fewer vulnerabilities. — [arXiv 2211.03622](https://arxiv.org/abs/2211.03622)
- MSR '26 and silent-PR studies: merge acceptance ≠ quality, and many agent PRs get no discussion. Review must be substantive. — [arXiv 2601.20109](https://arxiv.org/abs/2601.20109); [arXiv 2601.21102](https://www.arxiv.org/pdf/2601.21102)

### Inferences
- A defensible priority order of gates for a Java project coded ~100% by agents:
  1. Build plus tests must pass, with tests derived from the spec.
  2. SAST with taint rules (XSS/log injection/SQLi) as blocking.
  3. Secret scanning, including agent config and memory files.
  4. Dependency/SCA checks, including verification that packages exist and are reputable.
  5. Static-analysis quality gate on new code, with duplication and error-masking rules.
  6. Mutation-score threshold on changed code.
  7. PR size limit (small batches).
  8. Human review with a checklist (security, error handling, duplication).
  9. Agent sandbox with least privilege.
- Coverage thresholds alone are the weakest gate, according to the evidence.

### Gaps
- No study compares the *relative effectiveness* of these gates against each other for AI-generated code. The ranking above is an inference from where the evidence shows the largest failure rates and the weakest proxies.
