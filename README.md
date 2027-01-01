# CodeWINtage

**Software service delivery and practical learning platform**

CodeWINtage is a React application backed by Java 25, Spring Boot 3.5 and PostgreSQL 17. It supports three account roles and two product tracks.

## What the platform supports

- **Pro clients:** submit software proposals, track approvals, projects and milestones, view invoice/payment records, download private contract and deliverable revisions, acknowledge receipt, and exchange project messages.
- **Nano students:** browse published learning tracks, enroll, read lessons, record progress, take server-graded assessments and obtain verifiable course-completion certificates. Curated resources and internal or approved opportunities are available through the student portal. Nano also includes article/video lesson formats, daily learning streaks and a GitHub-style activity heatmap, a versioned DSA catalog, private coding drafts and gated submission history.
- **Administrators:** manage accounts, review requests, create projects, update milestones, manage billing and private documents, communicate with clients, publish learning content, review student progress and applications, and revoke certificates.

The payment ledger records externally received payments; it does not charge customers or generate statutory tax invoices. Document acknowledgements are not legal signatures. Course completion certificates are not accredited qualifications.

## Stack

| Layer | Technology |
|---|---|
| Frontend | React 19, Vite, Tailwind CSS, React Router |
| Backend | Java 25, Spring Boot 3.5, Maven, Spring Security, JPA/JDBC |
| Storage | PostgreSQL 17, Flyway migrations |
| Security | BCrypt, session authentication, CSRF, verified-email production policy, password recovery, rate limits, audit records, fail-closed configured upload scanner |
| Deployment | Docker Compose, Caddy HTTPS reverse proxy, PostgreSQL, ClamAV, SMTP provider |
| Verification | GitHub Actions, Java/PostgreSQL integration tests, Chromium browser tests, container image builds |

## Run locally

Prerequisites: Java 25, Maven, Node.js 22 and Docker Compose (or an existing PostgreSQL database).

```bash
# Terminal 1: backend
cd backend
export DB_PASSWORD='choose-a-private-local-password'
docker compose up -d --wait
mvn spring-boot:run
```

```bash
# Terminal 2: repository root
npm ci
npm run dev
```

Open `http://localhost:5173`. Vite proxies API requests to Spring Boot at port 8080. Use the same database password when running `mvn verify` from the backend directory. Demo/sample marketing content is not verified customer evidence; replace it before launch.

## Documentation

- [Implementation roadmap and test evidence](docs/IMPLEMENTATION_ROADMAP.md)
- [Backend API and security configuration](backend/README.md)
- [AWS / Docker production deployment guide](docs/PRODUCTION_RELEASE.md)
- [Nano enhancement implementation plan and evidence](docs/NANO_ENHANCEMENT_PLAN.md)
- [Isolated Java 25 judge staging runbook](docs/JUDGE_WORKER.md)
- [Production Compose template](compose.production.yml)

## Branches and release status

Development occurs on `feature/backend-foundation` for Pro and Nano. The verified Pro-only deployment snapshot is commit `f1329a08b5c44987d1c1a5a3e6b7453982ece562`. The verified combined Pro + Nano MVP snapshot is commit `152a13065412f5fcc1f7e7eedec0f734808751aa`. Final CI passed 23 backend tests, three browser scenarios, the React build, Compose validation and both Docker image builds. See the roadmap and [CI evidence](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53134328923).

The verified enhanced Pro + Nano candidate is commit `16c6fd33008e279bafbfaa63a550ac2fe43471f8`. [Combined CI](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53161558774) passed 28 backend tests, four Chromium scenarios, 14 mocked judge-worker unit tests, React and container builds, Caddy/Compose and script validation. Java 25 judging is disabled by default and requires a separately reviewed gVisor worker on dedicated staging infrastructure; Python/C++ support is currently editor-only. No live judge or AWS staging has been certified.

The default branch is intentionally not changed until actual staging and production release gates are satisfied. Automated tests and image builds do not constitute a live AWS deployment. Configure real SMTP, domain/HTTPS, scanner, backups, monitoring, retention policies and staging verification before customer use.

## Contact

- [Website](https://codevantage.in)
- [WhatsApp](https://wa.me/919606578966)

The project is proprietary to codeWINtage.
