# Nano enhancement — implementation plan

**Status:** Development implementation and combined automated verification complete; real deployment and live judging activation are pending.  
**Base:** Verified Pro + Nano MVP on `feature/backend-foundation` (Java 25, Spring Boot, PostgreSQL, React). Keep `master` unchanged until production release gates pass.  
**Scope:** Learning activity, video/article lessons, DSA workspace and automated judging. Placement Management System linking and SSO are deferred to a separate future phase. Keep Pro login and existing workflows unchanged.

## Verified implementation checkpoint

Commit `16c6fd33008e279bafbfaa63a550ac2fe43471f8`, [passing combined CI](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53161558774): **28 Java/PostgreSQL backend tests, 4 Chromium browser scenarios, 14 Python judge-worker unit tests**, React production build, Compose and Caddy validation, backup/restore script syntax checks, and both Docker image builds passed. The initial browser run exposed a dropdown locator/accessibility issue; corrected and full retry passed. Worker review also corrected an attach/exit-state mismatch that could have mistaken lost output for success.

| Chunk | Development status | Remaining real-world gate or scope limit |
|---|---|---|
| 1. Lesson formats and activity | Verified | Linked approved YouTube/Vimeo videos use explicit self-reported completion; no verified playback tracking or media-host integration. Article timing is a reading aid, not proof. |
| 2. Activity grid and streaks | Verified | Calendar gap/time-zone/privacy tests passed; production load and accessibility review still needed. |
| 3. DSA workspace | Verified | Versioned problem catalog, private per-language drafts, filters and admin authoring. Java/Python/C++ editing; actual language runtime restricted to Java. |
| 4. Submission judge | Code + mocked protocol verified | Java 25 worker never executes within main backend; real gVisor host, private TLS ingress, image, runtime and resource-limit verification are mandatory. Memory metrics remain null when unavailable. |
| 5. Integration and operations | Automated release checks passed | Owner AWS staging, deployment/restore drills, monitoring, security review and operational sign-off remain. Live judge default-off; optional additional activity/editor rollout toggles and provider-specific playback telemetry are not shipped. |

Placement integration and common student sign-in remain deferred. Full production readiness is **not established** by this CI run. Follow the [production guide](PRODUCTION_RELEASE.md) and [isolated judge runbook](JUDGE_WORKER.md). No AWS resources created, no master merge, no live code execution enabled.

## Target student experience

Sign in → open Nano dashboard → see current and longest streak and a GitHub-style daily activity grid → study an article or video → take assessments → open DSA practice → select a problem and language → enter code → submit → see a reliable verdict and submission history. A first accepted solution contributes to the learning activity grid. Admins manage learning content, coding problems and test cases. Certificates maintain their existing eligibility rules unless a future course explicitly requires coding.

## Chunk 1 — Lesson formats and meaningful activity

Initial implementation passed [CI 53158997607](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53158997607) (24 backend tests and 3 browser scenarios, React and Docker builds). Article activity uses bounded server-timed engagement and explicit completion. Approved external YouTube/Vimeo video links use explicit self-reported completion; integrated playback telemetry remains a future extension when a media provider is selected.
- [x] Extend lesson content to support ARTICLE and VIDEO while preserving existing text lessons and progress records; store safe approved video references and article content.
- [x] Add article reading progress and explicit self-reported external video completion.
- [ ] Add provider-specific video playback/resume after selecting a media provider. For supported video playback, count completion after a configured threshold (initially 90% of duration watched, with bounded, deduplicated playback progress); for articles, use a configurable reading threshold and a completion confirmation. Do not claim that playback or scrolling independently proves learning.
- [ ] Keep raw playback updates separate from meaningful activity; throttle and validate updates, reject implausible jumps and unauthorized lesson access. Unsupported third-party embeds use honest self-reported completion.
- [x] Add append-only, server-timestamped learning activity records linked to the authenticated student and validated source actions. Backfill trustworthy lesson completions and assessment attempts from existing timestamps; no invented history.
- [x] Count a lesson completion once, each valid graded assessment attempt (with attempt-rate/anti-abuse controls), and later the first accepted solution per problem. Logins, page opens, refreshes and duplicate submissions do not count.
- [ ] Test legacy lessons, ownership, duplicate events, retries, mobile/accessibility, playback/reading thresholds and completion rules.

## Chunk 2 — Daily heatmap and streaks

The activity API, timezone setting, current/longest streak, active days, interactive 365-day heatmap and private history passed the same CI run. Additional edge-case testing will accompany combined release verification.
- [x] Student-only activity API returning the last 365 days, counts by type, current/longest streak and active days. A custom date range is optional later.
- [x] Store UTC timestamps, calculate calendar days in a documented student time zone (default Asia/Kolkata, with configurable profile time zone and consistent recomputation). Define current streak as consecutive active days through today or yesterday if today is still open.
- [x] Stable source IDs, indexed student/time aggregation and timezone recomputation preserve event counts. Daily rollup can be added if volume warrants it.
- [x] Render an accessible responsive 52/53-week contribution grid with weekday/month labels, zero-activity days, color legend and date/count details; show a breakdown for lessons, quizzes and coding. Avoid reliance on color alone.
- [ ] Verify midnight boundaries, leap days, gaps, initial zero state, reload, account isolation and mobile browser flows.

## Chunk 3 — DSA catalog and coding workspace
- [x] Versioned problems with title, statement, difficulty, topics, examples, stdin/stdout format, constraints, language-specific starter code, version-level execution limits and publication status.
- [x] Admin draft/edit/test/publish/archive workflow; require valid samples and hidden tests before publish. Preserve immutable published versions for historical verdicts.
- [x] Student catalog with filters for topic, difficulty, solved status and pagination; a split problem/editor view, accessible plain-text fallback, language selector, autosaved drafts per student/problem/language and submission history.
- [x] Java 25 worker and Java/Python/C++ editor authoring.
- [ ] Enable Java only after real worker gates; enable Python/C++ execution only after their own isolation and correctness checks. Use original or properly licensed problems and tests. No copied proprietary problem database.
- [x] Implement ownership, CSRF, role restrictions, size limits and safe rendering; private source code and hidden tests never exposed to unauthorized students.
- [x] Use disabled judging controls until the worker is configured and verified. Editor-only mode must not pretend that code has been graded.

## Chunk 4 — Secure, low-cost submission judge
**Decision:** Codeforces-inspired, submit-only asynchronous judging. No execution on keystrokes, no AI-only pass/fail, no student code executed on the Spring Boot host. A LeetCode-like workspace is independent of the judging model. Start with a small isolated worker pool, not a large competitive-programming platform.

Architecture:
```
React → authenticated Spring API → PostgreSQL submission table / durable job queue
                                      ↓ restricted job dispatch
          separate worker host → ephemeral sandbox → compile/run/check
                                      ↓ authenticated result channel
                           Spring API → persisted verdict → student
```

- [x] Define immutable source/problem/runtime version, idempotency key, submission owner, status, timestamps, job lease, retry count, verdict, passed/total tests, bounded runtime and memory metrics. Initial durable queue can use PostgreSQL transactional leasing and renewal; migrate to a dedicated queue only if needed. Never grant untrusted execution database access.
- [x] Submit API enforces Nano role, published problem, allowed language, source/queue/rate limits, per-user concurrency and global backpressure. Return submission ID immediately; poll with backoff. Worker results use a narrowly scoped service identity, verified job lease and idempotent state transition.
- [x] Separate mandatory gVisor worker implementation with fail-closed policy and pinned image configuration.
- [ ] Independently review and verify the isolated runtime (dedicated judge service or microVM-grade isolation), separate from web/database hosts and secrets. No privileged containers, Docker socket, host mounts, cloud metadata, outbound network or access to production VPC services. Sandbox compilation too. Run as unprivileged identity, immutable runtime plus bounded ephemeral filesystem, CPU/memory/process/file/output/wall-time quotas, terminate whole sandbox and clean up on every outcome. A plain container alone is not a sufficient boundary. Keep worker images pinned, patched and scanned.
- [x] Judge compiles once where applicable, runs representative cheap tests first, stops on first failing test, then executes remaining hidden correctness and performance tests. Use fresh execution environments as needed so tests do not influence one another. Acceptance requires all tests passing. Keep hidden expected outputs in trusted judge code, not accessible to submitted programs.
- [x] Implement verdicts: QUEUED, COMPILING, TESTING, ACCEPTED, WRONG_ANSWER, COMPILATION_ERROR, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, MEMORY_LIMIT_EXCEEDED, OUTPUT_LIMIT_EXCEEDED and SYSTEM_ERROR. Distinguish infrastructure failure from student failure; retry only transient infrastructure errors; dead-letter exhausted jobs.
- [x] Record accepted solution once per student/problem for the activity feed. Report useful bounded feedback; never reveal hidden cases or secrets. Source and execution logs subject to retention policy.
- [ ] Test correct/incorrect code, malformed source, timeout, memory/process/output limits, isolation/egress denial, queue saturation, worker failure/retry, unauthorized access, publication/version changes and duplicate requests. Security review and staging isolation verification are mandatory before enabling real student execution.

## Chunk 5 — Integration, operations and release
- [x] Browser scenarios cover course completion, quiz, private DSA draft and admin problem publication; Java protocol integration tests cover queued submission, verdict, ownership, retries and activity.
- [ ] Real staging browser scenario: student submits a DSA solution to the isolated worker and sees verdict/history and activity grid update. Include a separate failing/queued scenario and authorization checks; existing Nano and Pro flows remain regression-tested.
- [x] Migration validation, Java 25 integration tests, frontend/build tests, Docker builds and independent mocked worker tests.
- [ ] Complete dependency/image scanning and real isolated staging checks. Use synthetic test submissions only; verify real worker boundaries and load in isolated AWS staging before launch.
- [ ] Track queued/running submissions, queue delay, worker health, verdict distribution, CPU/memory utilization, costs and rejected rate-limit requests. Configure alarms, retention, backups, restore drills and a kill switch for the judge.
- [ ] Start with tightly capped capacity and submission quotas; benchmark representative problems and define budgets from observed CPU seconds/memory and hosting cost. Scale only when demand justifies it. Keep the core Nano/Pro platform usable if judge service is down.
- [x] Implementation roadmap, deployment runbook and CI evidence updated.
- [ ] Confirm privacy/source-retention policy before production. Keep the current verified release checkpoint available; no merge or deploy without release readiness.
- [x] Live judge off by default, separate backend and worker activation gates.
- [ ] Additional optional activity/editor rollout switches. Release progressively; maintain rollback paths and compatibility with existing records.

## Compute/cost decision

| Option | Infrastructure | Reliability | Recommendation |
|---|---|---|---|
| Editor only | Very low | No automated verdict | Workspace phase |
| AI review | Low server setup; per-request model cost | Probabilistic; can miss edge cases | Optional later feedback, not grading |
| Isolated submit-only judge | Separate constrained worker cost | Deterministic against the test suite | Selected approach |

Compile once; early failure; no automatic runs; bound queue, test suite and execution resources. Cache only exact results for the same student, problem version, source hash, runtime version and judging configuration if safe; cache hits must never inflate streaks. Add optional sample-run debugging or AI explanations only after measuring usage. Exact monthly cost depends on workload and safe isolation choice, not the UI brand.

## Definition of done

Each chunk is implemented on the shared development branch, tested through the actual user workflow, documented, and supported by CI evidence before being marked complete. Live execution stays disabled until real isolation and operational checks pass. Existing MVP AWS staging and production release obligations remain open. This plan is not approval to deploy or merge, and it does not include Placement Management System integration.

References: [Codeforces submission objects](https://codeforces.com/apiHelp/objects#Submission), [Codeforces judging rules](https://codeforces.com/blog/entry/4088), [LeetCode Run vs Submit](https://support.leetcode.com/hc/en-us/articles/32442719377939-How-to-create-test-cases-on-LeetCode).
