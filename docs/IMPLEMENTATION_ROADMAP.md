# CodeWINtage — Implementation Roadmap

> Living implementation checklist and handover record. Last updated: 2027-01-01. Mark a chunk complete only after implementation and verification.

## Product goal
- **Pro:** software-service clients request and track projects, milestones, billing, deliverables and communication.
- **Nano:** learners explore tracks, build projects, complete assessments and earn verifiable certificates.
- **Admin:** manages accounts, project delivery, billing, support and education operations.

Prioritize the working Pro portal before expanding the Nano learning platform.

## Technical baseline and release state
| Area | Decision |
|---|---|
| Repository | `vikram583135/CodeVantage_Site` |
| Single development branch | `feature/backend-foundation` (Pro + Nano) |
| Verified Pro-only checkpoint | `f1329a08b5c44987d1c1a5a3e6b7453982ece562` |
| Production/default branch | `master` — unchanged; do not merge until release gates pass |
| Frontend | React 19, Vite, Tailwind CSS |
| Backend | Java 25, Spring Boot 3.5, Maven |
| Database | PostgreSQL 17, Flyway migrations, JPA schema validation |
| Security | Server sessions, BCrypt, CSRF, HttpOnly/SameSite cookies, server-enforced roles |
| Local integration | Vite proxies /api to Spring Boot on 8080 |
| CI | Java 25 + PostgreSQL tests, React build, Chromium end-to-end tests |

[Development branch](https://github.com/vikram583135/CodeVantage_Site/tree/feature/backend-foundation) · [Backend setup and APIs](../backend/README.md)

## Completed and verified
| Chunk | Implementation | CI evidence |
|---|---|---|
| 1. Backend foundation | Spring Boot, PostgreSQL Compose, health endpoint, secure initial config, Java 25 migration | [Passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53124756646) |
| 2. Accounts/authentication | Persistent accounts; Nano/Pro/Admin roles; registration, BCrypt, login/logout, session rotation, admin bootstrap/listing | [Passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53125214621) |
| 3. React integration | Real authenticated API flow, role-protected portals, admin account screen, no mock authentication | [Passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53126192501) |
| 4. Pro project requests | Requirements, budget, deadline, admin review/decision/feedback, client isolation | [Passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53127192455) |
| 5. Active projects/milestones | Accepted proposals converted uniquely; admin-managed milestones; calculated progress and client isolation | [Passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53128045621) |

Verified baseline: **11 backend integration tests and 2 real Chromium scenarios passed** at chunk 5. This development branch is not production-ready.

## Chunk 6 — Pro invoices and payment tracking (COMPLETE)
- [x] Add invoice/payment records linked to active projects and owners.
- [x] Admin draft and explicit invoice issuance; clients see only their issued invoices.
- [x] Manually record partial/full payments with amount, date, method and unique reference.
- [x] Compute precise paid amount, balance and status (draft, issued, partial, paid, overdue).
- [x] Reject duplicate references, overpayments, payments to drafts and cross-client access.
- [x] Admin and client dashboards with payment history.
- [x] PostgreSQL, React build and Chromium workflow verified: [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53128760244). 12 backend tests and 2 browser scenarios passed.

Internal bookkeeping only: no live payment gateway, money transfer, automatic payment verification, refunds or statutory tax invoice. Select an approved provider and define requirements before adding live processing, signed webhooks, reconciliation or compliant invoices.

## Chunk 7 — Contracts, file sharing and deliverables (COMPLETE — development scope)
- [x] Project-linked documents with ownership, type, revision and status metadata.
- [x] Admin publishes contracts/deliverables; client accesses only their own project files.
- [x] Private PostgreSQL file storage, authenticated downloads, file size and signature validation.
- [ ] Production gate: malware scanning/quarantine, file retention, quotas and backup policy.
- [x] Client acknowledgement/feedback workflow; no claim of legally binding e-signature without separate requirements.
- [x] Data isolation, invalid uploads, revisions and end-to-end delivery verified. [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53130187590): 13 backend integration tests and 2 Chromium scenarios.

## Chunk 8 — Messaging and notifications (COMPLETE)
- [x] Persistent project conversations between authorized client and staff/admin.
- [x] Paginated history, message timestamps, unread indicators and in-app notifications for project/billing/delivery events.
- [x] Safe rendering and server membership enforcement.
- [ ] Production gate: additional messaging abuse/edge rate limits and monitoring.
- [ ] Email notifications only after provider, preferences, consent and credential handling are agreed.
- [x] Access isolation, delivery and notification read state verified: [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53130663392), 14 backend and 2 browser scenarios.

## Chunk 9 — Production hardening (CODE VERIFIED; STAGING AND RELEASE PENDING)
- [x] Account verification/recovery code, database authentication throttles, session revocation, security audit records, admin bootstrap and fail-closed scanner integration. Mocked email and scanner policy tests passed.
- [ ] Production security review, real SMTP/scanner verification, team/MFA policy, additional edge limits and retention operations.
- [x] Docker deployment template, secured production profile, same-origin HTTPS reverse proxy configuration and secret placeholders. Docker Compose configuration and both image builds passed.
- [ ] Verify actual AWS staging HTTPS, DNS, secure cookies, secrets, scanner and restricted network.
- [x] Backup and staging restore-drill scripts documented.
- [ ] Configure scheduled encrypted off-host backups and demonstrate restoration.
- [x] Health and readiness endpoints include database and upload-scanner status; security audit records are implemented.
- [ ] Configure live monitoring, alerts, structured-log retention and operational workflows on AWS.
- [ ] Dependency/security scan, accessibility, mobile responsiveness, privacy and retention review, performance optimization.
- [ ] Remove demo-only claims and unfinished buttons before customer use; ensure displays are truthful.
- [ ] Staging end-to-end verification with synthetic data and deployment compatibility (Java 25, PostgreSQL 17, domain/TLS).
- [ ] Review branch diff and latest CI, resolve conflicts, confirm readiness and merge only when approved for production. Verify deployment and rollback path.

Pro definition of done: real registration → request → admin acceptance → project → milestone tracking → billing → contracts/deliverables → communications, with access control and production gates verified.

## Nano learning platform — all five MVP chunks verified
- [x] Nano chunk 1: database-backed tracks, ordered modules, text lessons, admin draft/publish workflow, public catalog and student enrollment. [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53131830076): 19 backend tests, 3 Chromium scenarios and both Docker builds.
- [x] Nano chunk 2: real learning progress, completion records and student/admin dashboards. [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53132564755): 20 backend and 3 browser tests plus Docker builds.
- [x] Nano chunk 3: assessments, quizzes and grading. [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53133006366): 21 backend tests, 3 browser scenarios and Docker builds.
- [x] Nano chunk 4: verifiable certificates. [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53133410708): 22 backend tests, 3 Chromium scenarios and both Docker builds.
- [x] Nano chunk 5: resource vault, draft editing/archival, internal opportunities and administrator-reviewed applications. [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53134328923): 23 backend tests, 3 Chromium scenarios, React build and both Docker builds.
- [x] Student/admin authorization and end-to-end learning workflow verified.
- [ ] Before customer launch: author genuine learning content and approved resources/opportunities, review privacy/retention policies and complete staging. Paid courses, external employer integrations, advanced moderation and proctored examinations are optional future scope.

## Marketing and performance
- [ ] Accurate service/portfolio copy, genuine reviews and client case studies.
- [ ] Working downloads, consultation booking and lead capture.
- [ ] SEO titles/descriptions, sitemap, accessibility, mobile and reduced-motion support.
- [ ] Optimize heavy 3D/animation bundles and measure performance.
- [ ] Agreed privacy/legal information and analytics consent.

## Working agreement
1. Work in the feature branch; keep master unchanged until release-ready.
2. Define each chunk, add migrations/API rules, integrate frontend, and document.
3. Verify database validation, permissions, and the actual browser workflow.
4. Mark complete only when the latest implementation passes CI; record the run link, test counts and unresolved risks.
5. Update this document after every chunk and list the next action.
6. Do not expose secrets, turn on real payments, or deploy/merge prematurely.

**Pro implementation checkpoint:** [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53131234464) — 18 backend tests, 2 Chromium scenarios, React production build, Compose validation and both Docker image builds. Master and production are unchanged. [AWS and self-deployment instructions](PRODUCTION_RELEASE.md). Real staging, provider configuration and release gates remain the owner's responsibility.

**Full Pro + Nano MVP checkpoint:** commit `152a13065412f5fcc1f7e7eedec0f734808751aa`. [Final passing CI](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53134328923). All planned Pro and Nano implementation chunks are complete and tested. Development remains on `feature/backend-foundation`; historical `feature/nano-learning` is retained unchanged. Master has not been merged or deployed.

**Immediate next action:** owner deploys synthetic-data AWS staging using [the deployment guide](PRODUCTION_RELEASE.md), choosing the verified Pro-only, original full MVP, or enhanced checkpoint below, and verifies real SMTP, TLS, scanner, backup restoration, security/privacy and release gates. Marketing/performance improvements and real learning content remain launch work. Merge only after actual production readiness is established.

## Nano enhancements (development and combined CI verified)
- [x] Initial lesson formats, server-owned activity and 365-day streak heatmap: [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53158997607), 24 backend tests, 3 browser scenarios, React and Docker builds. External video viewing is self-reported; article engagement is not proof of comprehension.
- [x] Versioned DSA catalog, admin problem/test authoring, private drafts, student editor, hidden-test isolation and browser workflow.
- [x] Durable queued submission protocol: ownership, idempotency, quotas, worker authentication, renewable leases and bounded retries, private verdicts and first accepted solution activity.
- [x] Separate compile-once Java 25 gVisor worker implementation, early failure, fresh sandbox per test, bounded resource/output policy and cleanup. No ordinary-runtime fallback; live judging disabled by default. Python/C++ editor-only.
- [x] Deployment hardening: separate networks, capability-restricted read-only backend, bounded logs, block judge private API at public ingress, request size limits, safe backup checksums and staging restore safeguards.
- [x] Combined [CI passed](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53161558774): 28 backend tests, 4 Chromium scenarios, 14 worker unit tests, React build, Compose/Caddy validation, shell syntax and both Docker builds.
- [ ] Real AWS staging and independent worker-isolation/security verification (see [judge worker runbook](JUDGE_WORKER.md)); keep live judging disabled until passed. Review data retention, real content, monitoring, security and launch gates.
- [Full enhancement plan and scope limits](NANO_ENHANCEMENT_PLAN.md). Verified enhanced checkpoint: `16c6fd33008e279bafbfaa63a550ac2fe43471f8`. Master remains unchanged.
- Placement integration and shared student SSO remain deferred; not part of this enhancement plan.
