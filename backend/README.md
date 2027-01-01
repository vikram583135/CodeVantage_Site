# CodeWINtage backend

A Java 25 / Spring Boot 3.5 Maven service alongside the existing React frontend. It includes PostgreSQL, JPA, validation, Spring Security, Actuator, Flyway database migrations and server-side user accounts. React now uses the backend session APIs. The Pro and Nano portals now use real backend workflows. A production-like AWS staging deployment is still required before customer launch.

## Run locally

Prerequisites: JDK 25, Maven 3.6.3+ and Docker Compose (or an existing PostgreSQL instance).

From the repo root:

```sh
cd backend
# Choose a local-only database password; do not commit it.
export DB_PASSWORD='replace-with-your-local-password'
docker compose up -d --wait
mvn spring-boot:run
```

In another terminal:

```sh
curl http://localhost:8080/api/health
```

Expected response with the database available: `{"status":"UP"}`. Authentication endpoints are listed below; other endpoints are denied unless explicitly authorized.

To run integration tests, leave PostgreSQL running and use the same DB_PASSWORD in your environment:

```sh
mvn verify
```

Optional overrides: DB_URL (JDBC connection string), DB_USER, PORT. The config validates existing schema rather than changing production tables automatically. Never publish credentials; use environment variables. Stop the local database with `docker compose down` (the named volume retains your data).

## Account API (JSON)

Use the same origin for React and the API in production (reverse proxy /api to Spring). For each browser session, first call GET /api/auth/csrf. Include the returned headerName and token as a request header for POST requests, and preserve the session cookie (credentials: same-origin). Refresh the CSRF token after login or logout.

- POST /api/auth/register: name, email, password, role (nano or pro), company (required for pro), stream (optional for nano). Returns 201 with a safe account profile; no password hash.
- POST /api/auth/login: email, password. Returns the account profile and a server session. Role is retrieved from PostgreSQL, not the client.
- GET /api/auth/me: current account profile.
- POST /api/auth/logout: invalidates the server session.
- GET /api/admin/accounts?page=0&size=20: paginated account listing for administrators only.

Use at least 12 password characters and no more than 72 UTF-8 bytes. BCrypt hashes are stored; plaintext is never persisted. Flyway runs schema migrations on startup.

## Bootstrap the first administrator

Only a trusted server operator may create administrators. Set ADMIN_EMAIL and ADMIN_PASSWORD (strong, unique values in the deployment secret store) and temporarily activate the bootstrap-admin Spring profile. Restart once without that profile or admin secrets after creation. Existing regular accounts are never promoted. Do not share credentials or run this profile for normal startup.

## Pro project request API

- POST /api/pro/project-requests: title, description, optional budgetInr (integer INR), optional targetDate (ISO date). The account is taken from the authenticated session, never from the request body.
- GET /api/pro/project-requests?page=0&size=20: list requests owned by the authenticated client.
- GET /api/pro/project-requests/{id}: get an owned request; other clients receive 404.
- GET /api/admin/project-requests?page=0&size=20: list client requests with their account profile for admin review.
- POST /api/admin/project-requests/{id}/review: status (UNDER_REVIEW, ACCEPTED, DECLINED) and reviewNotes (visible to client). Valid transitions: SUBMITTED → UNDER_REVIEW → ACCEPTED or DECLINED. Decline requires a reason.

Mutation requests require a CSRF token. Accepted requests are proposals only, not invoices or signed contracts.

## Active projects and milestones

An accepted proposal does not automatically become a project. An administrator explicitly starts it when the engagement is ready; the unique request relationship prevents duplicates. Project progress is the percentage of milestones marked complete (zero until milestones exist).

- POST /api/admin/project-requests/{id}/start-project: starts one project for an accepted request.
- GET /api/admin/projects?page=0&size=20: list projects, their owners and milestones.
- POST /api/admin/projects/{id}/milestones: title, optional description and targetDate.
- POST /api/admin/projects/{id}/milestones/{milestoneId}/status: status (IN_PROGRESS or COMPLETED) and optional updateNotes. Valid transitions TODO → IN_PROGRESS → COMPLETED.
- GET /api/pro/projects?page=0&size=20 and GET /api/pro/projects/{id}: client-owned projects and milestones. Other clients receive 404.

This phase tracks progress; it does not authorize payments or establish a contract.

## Invoices and payment ledger

This is an internal INR billing record, not a statutory tax invoice or online payment gateway. It does not charge, refund, or verify transfers. Operators record only externally received payments; no bank/card details should be stored.

- POST /api/admin/projects/{id}/invoices: description, amount (INR, two decimals), dueDate; creates draft linked to project owner.
- POST /api/admin/invoices/{id}/issue: makes invoice visible to client.
- POST /api/admin/invoices/{id}/payments: positive amount, method (UPI, BANK_TRANSFER, CASH, OTHER), paymentDate, unique reference per invoice. Overpayments, duplicates and payments to drafts are rejected.
- GET /api/admin/invoices and GET /api/pro/invoices: paginated lists; clients receive issued invoices for their own projects only; GET /api/pro/invoices/{id} retrieves an owned issued invoice.

Status is derived from issued flag, remaining balance, paid amount and due date (DRAFT, ISSUED, PARTIAL, PAID, OVERDUE). Payment recording is transactional with a database lock. Refunds, corrections, actual payment collection, tax invoices and reconciliation are future scope.

## Project documents and deliverables

Admin publishes PDF, PNG or JPEG files (5 MB maximum) to active projects; matching content signature and extension are required. Bytes live in PostgreSQL, separate from metadata; downloads use authenticated attachment responses (never public URLs). Immutable revisions retain SHA-256 checksums. The latest revision can be acknowledged once by its client with optional feedback; acknowledgement is receipt only, not a legal signature.

- POST /api/admin/projects/{id}/documents: multipart title, kind (CONTRACT or DELIVERABLE), file.
- POST /api/admin/documents/{seriesId}/revisions: multipart file.
- GET /api/admin/documents and GET /api/pro/documents: authorized paginated document series with revision metadata.
- GET /api/admin/documents/{versionId}/download and /api/pro/documents/{versionId}/download: authorized file bytes.
- POST /api/pro/documents/{versionId}/acknowledge: optional feedback, latest revision only.

File-signature checks are not malware scanning. Production must add malware scanning/quarantine, retention/quota and private storage/backup controls before accepting real customer files.

## Project messaging and in-app notifications

- GET and POST /api/pro/projects/{id}/messages (owned project) or /api/admin/projects/{id}/messages (admin): paginated conversation; POST message body up to 3000 characters.
- GET /api/{pro|admin}/notifications: only the signed-in account's inbox and unread count.
- POST /api/{pro|admin}/notifications/{id}/read: mark only an owned notification read.
- Notifications are recorded alongside successful request, project, milestone, invoice, payment, document and message mutations. Text is rendered as plain text. The portal polls every 30 seconds; no email, SMS or external messaging is sent.

## Account lifecycle and deployment security

The production profile requires verified email, secure session cookies, SMTP and a configured private upload scanner. Reset/verification links use short-lived one-time tokens; only their hashes are stored. Password reset invalidates existing sessions. Database-backed login throttles and security/audit events are recorded without storing passwords or raw tokens.

- POST /api/auth/request-verification and /api/auth/forgot-password: account email; generic 202 response.
- POST /api/auth/verify-email: one-time verification token.
- POST /api/auth/reset-password: one-time reset token and new password.
- Local development has mail verification and scanner disabled by default. CI tests exercise the lifecycle with a mocked mail sender.
- Production config and Docker Compose template are in the repository; see [production checklist](../docs/PRODUCTION_RELEASE.md).

## Nano learning catalog and enrollment

The Nano branch replaces demo academy tracks with real database-backed content. Admin creates a draft track, adds ordered modules and text lessons, and publishes only when every module has a lesson. Published content is immutable in this initial version.

- GET /api/academy/tracks and /api/academy/tracks/{id}: published metadata and lesson outlines, no private lesson bodies.
- GET/POST /api/admin/learning/tracks: admin catalog and draft creation (title, description, category, level).
- POST /api/admin/learning/tracks/{id}/modules: title, optional description.
- POST /api/admin/learning/tracks/{id}/modules/{moduleId}/lessons: title and text body.
- POST /api/admin/learning/tracks/{id}/publish: publish validated curriculum.
- GET /api/admin/learning/lessons/{id}: admin lesson preview.
- POST /api/nano/learning/tracks/{id}/enroll: idempotent enrollment in a published course.
- GET /api/nano/learning/tracks: student's own enrolled tracks.
- GET /api/nano/learning/lessons/{id}: only a student enrolled in the lesson's published track can read its body.

Real persisted lesson completion and progress are now implemented; quizzes and server-graded assessment attempts are implemented; verifiable certificates are implemented; curated resources, content lifecycle and internal opportunities are also implemented. No paid-course transactions in this release.

## Nano lesson progress

- GET /api/nano/learning/progress: enrolled tracks plus completed and total lesson counts, percentage, and completed lesson IDs.
- POST /api/nano/learning/lessons/{id}/complete: idempotently mark a lesson complete, only for an authorized enrolled student.
- GET /api/admin/learning/progress: paginated student enrollment and completion summary for admins.

Progress is computed from completed lesson records, not from client-submitted percentages. Completion is a student self-report; assessment and certification remain separate.

## Nano assessments

Admins create assessments for published tracks, add up to 50 four-option questions and publish them. Published questions are immutable. Only enrolled students see published quizzes; correct answers are never delivered to the student.

- GET/POST /api/admin/learning/quizzes: list and draft (trackId, title, passPercent).
- POST /api/admin/learning/quizzes/{id}/questions: prompt, exactly four distinct options, correctIndex (0–3).
- POST /api/admin/learning/quizzes/{id}/publish.
- GET /api/nano/learning/quizzes and /api/nano/learning/quizzes/{id}: eligible quizzes, recent attempts and questions without answer keys.
- POST /api/nano/learning/quizzes/{id}/attempts: submissionId (UUID) and answer map {questionId: optionIndex}. The server validates all questions, calculates score, stores the attempt and returns pass status. Repeated submission IDs return the same attempt.

No proctoring or timed exam is implied; additional abuse controls and assessment policy are production gates.

## Nano completion certificates

Students qualify only after completing every lesson and passing every published assessment for an enrolled track (at least one assessment is required). The student must explicitly consent to sharing their name and track title via a unique verification link. Issuance is idempotent and stores a snapshot of completion criteria. A certificate is a CodeWINtage course-completion record, not an accredited qualification.

- GET /api/nano/learning/certificates: eligibility and existing certificates for the signed-in student.
- POST /api/nano/learning/tracks/{id}/certificate: publicConsent must be true.
- GET /api/academy/certificates/{code}: public verification; omits email, account ID and internal revocation reason.
- GET /api/admin/learning/certificates and POST /api/admin/learning/certificates/{id}/revoke (reason required).

The public verification route /verify/{code} supports print/save as PDF. Revoked certificates remain verifiable as revoked; they cannot be printed as valid or automatically reissued.

## Nano resource vault and opportunity management

- Admin can update track metadata while draft, archive/restore published catalog listings (existing enrollments remain accessible), and create/publish/unpublish HTTPS resource links.
- GET /api/nano/learning/resources returns published global resources or links for a student's enrolled tracks. External links are not fetched by the backend.
- POST /api/admin/learning/tracks/{id}/update (TrackInput) and /archive ({archived}) manage track lifecycle.
- Admin resource endpoints: GET/POST /api/admin/learning/resources; POST /{id}/visibility with published boolean.
- Admin opportunity endpoints: GET/POST /api/admin/learning/opportunities; POST /{id}/open with open boolean; GET /api/admin/learning/applications; POST /applications/{id}/review with status and feedback.
- Student opportunity endpoints: GET /api/nano/learning/opportunities; POST /opportunities/{id}/apply with a statement; GET /api/nano/learning/applications.
- Opportunities are internal/approved listings administered in CodeWINtage, not real external applications or placement guarantees. Applications are unique per student/opportunity and controlled by review transitions. No resume upload or external email is sent.

## Production gates

The code is not yet a production release. Configure a real staging host, HTTPS/domain, approved SMTP credentials, scanner, backups, monitoring, privacy and accounting requirements. Verify actual email delivery, malware scanning, Docker deployment, restoration and full user flows in staging. Never use real customer credentials or files until approved release gates are satisfied.
