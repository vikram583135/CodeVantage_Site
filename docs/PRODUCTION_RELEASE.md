# CodeWINtage production release gates

This is a **deployment template, not an active production deployment**. Never merge or publish customer access until the checklist is confirmed on a staging environment. Java 25, PostgreSQL 17, HTTPS, SMTP and malware scanning are required for the production profile.

## Verified enhanced release candidate

For both Pro and Nano with streaks and DSA workspace, use exact tested commit `16c6fd33008e279bafbfaa63a550ac2fe43471f8` instead of the historical Pro-only checkpoint below. [Combined passing CI](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53161558774) verified backend, browser, worker unit tests and deployment configuration; it did not deploy to AWS. First stage with the judge disabled. Do not set `JUDGE_ENABLED` or `JUDGE_ISOLATION_VERIFIED` true until the [separate worker staging runbook](JUDGE_WORKER.md) passes independent review and real-host tests. The standard public Caddy route intentionally blocks private worker traffic. Production remains owner-managed.

## 1. Deployment instructions (self-hosted Docker Compose)

1. Prepare a Linux server with Docker Engine and Compose v2, Git, and a domain you own. Point the DNS A/AAAA records to the server and allow TCP 80 and 443. Do not expose port 5432, 8080 or 3310.
2. Clone and check out the immutable tested Pro-only checkpoint for staging. The development branch now includes additional Nano work; use this exact commit for a Pro-only deployment:

```bash
git clone https://github.com/vikram583135/CodeVantage_Site.git
cd CodeVantage_Site
git checkout f1329a08b5c44987d1c1a5a3e6b7453982ece562
cp deploy/production.env.example .env
chmod 600 .env
```

3. Edit `.env` privately: set SITE_DOMAIN to your staging hostname (no https prefix), a unique DB_PASSWORD, and SMTP_HOST/PORT/USERNAME/PASSWORD and APP_MAIL_FROM from your approved mail provider. Never commit the file. Configure sender verification and DNS records required by the provider.
4. Validate configuration and build the containers:

```bash
docker compose -f compose.production.yml config --quiet
docker compose -f compose.production.yml build
docker compose -f compose.production.yml up -d db clamav
docker compose -f compose.production.yml ps
```

5. Bootstrap the first administrator **before** publishing the site. Use a secure terminal and do not paste the password into command history:

```bash
read -r -p 'Admin email: ' ADMIN_EMAIL
read -rs -p 'Admin password (12+ characters): ' ADMIN_PASSWORD; echo
export ADMIN_EMAIL ADMIN_PASSWORD
docker compose -f compose.production.yml run --rm --no-deps \
  -e SPRING_PROFILES_ACTIVE=production,bootstrap-admin \
  -e ADMIN_EMAIL -e ADMIN_PASSWORD backend
```

Wait for the initial administrator to be created and the application startup to complete. Stop the one-time container with Ctrl+C, then run `unset ADMIN_EMAIL ADMIN_PASSWORD`. If an admin already exists, bootstrap will leave it unchanged. Do not run this profile for regular operation.

6. Start the regular deployment and inspect service state:

```bash
docker compose -f compose.production.yml up -d
docker compose -f compose.production.yml ps
docker compose -f compose.production.yml logs --tail=100 backend web clamav
```

7. Visit `https://YOUR-DOMAIN` and `https://YOUR-DOMAIN/api/health/readiness`. Caddy obtains TLS when DNS and firewall are correct. Wait until readiness is UP (including database and malware scanner). Verify admin login, real staging verification/reset email and the entire Pro workflow using synthetic test accounts. Do not use real customer records in staging.
8. To stop staging without deleting data: `docker compose -f compose.production.yml down`. Do not add `-v`, which deletes persistent volumes.

## 2. Provision and verify staging
- Select a Linux VM or container host with Docker Compose, disk capacity for PostgreSQL and uploaded files, firewall and monitoring. Verify build image tags and supported versions.
- Use a separate staging domain and database with synthetic data. Confirm DNS/TLS. Only public Caddy ports 80/443 should be publicly exposed; no direct DB, backend, scanner or worker protocol. The site Compose configuration segments edge, app, database, scanner and egress networks. Validate routing, SMTP and signature updates from staging; ordinary network separation is not a sandbox.
- Copy deploy/production.env.example to a private, untracked .env. Set strong unique DB credentials and approved SMTP provider credentials in a secret store. Configure SPF/DKIM/DMARC and verified sender domain. Never paste credentials into chat or commit them.
- Build and start: docker compose -f compose.production.yml up -d --build. Inspect health, logs and scanner readiness; verify HTTPS, secure cookies, reverse proxy paths, CSP/asset loading and no public internal ports.
- Provision the initial admin by running the backend once with production,bootstrap-admin profiles and temporary admin credentials through a secure operator mechanism; restart without those credentials/profile. Do not promote public accounts.
- Test email verification and password reset with a real staging mail provider and authorized test mailbox. Review delivery failures, expiry and session invalidation.
- Upload a normal test document plus a standard harmless scanner test fixture in staging. Confirm clean file accepts, known test signature rejects, scanner outage fails closed. No real customer files in staging.

## 3. Security and operations before release
- [ ] Validate rate limiting at multiple IPs through the trusted reverse proxy; implement additional edge limits, quotas and abuse monitoring.
- [ ] Confirm account verification and recovery email delivery; review admin lifecycle and MFA requirements.
- [ ] Check security headers, CSP, `Cache-Control: no-store` on API responses, session cookie security, role/ownership controls and audit events. Confirm the edge returns 413 for requests exceeding its 7 MB limit and rejects public `/api/judge/*`. Validate that the backend's non-root, capability-free, read-only container and bounded tmpfs support startup, uploads, login and email. Confirm log rotation/collector settings protect against disk exhaustion and preserve approved retention. Perform a dependency and application security review; resolve critical/high vulnerabilities or document an approved mitigation.
- [ ] Provision encrypted backups with retention and off-host copy. Run `bash deploy/backup.example.sh`, preserve the `.dump` and `.dump.sha256` together, and run `RESTORE_DRILL_CONFIRM_STAGING=YES bash deploy/restore-drill.example.sh <archive.dump>` only after confirming the separate staging Docker context; compare expected schema/data counts and test the recovered application. The scripts check archive readability and SHA-256, not authenticity; use encrypted, access-controlled off-host storage and verify restore access.
- [ ] Configure alerts for /api/health, /api/health/readiness (internal check if exposed), application errors, database disk and scanner availability. Avoid confidential logs and secret leakage.
- [ ] Define retention/quota/deletion policy and customer privacy terms; verify billing/accounting requirements. Manual payment ledger is not an online gateway or statutory tax invoice. Acknowledging receipt is not a legal signature.
- [ ] Review truthful marketing content, mobile layout, accessibility, performance, and all unfinished features before public launch.
- [ ] Test the entire Pro lifecycle end-to-end in staging with separate roles, including declined requests, multi-client isolation, missing or failed email/scanner services, and rollback.
- [ ] Create a release tag and record the last-good image/version/commit, database migration and rollback plan. Review branch diff and latest CI. Merge into master only when these conditions are met and the production rollout is authorized.
- [ ] Verify production health, HTTPS, login and monitoring after rollout; keep previous release available for rollback.

Token and throttle-table records require retention cleanup (e.g., delete expired account_action_tokens and throttle buckets older than two days as part of an approved operational job). Never delete billing, audit or client files without retention approval. Log and investigate failed security events without recording credentials or tokens.

## 4. AWS deployment option (recommended initial architecture)

Use a single EC2 instance for the included site Compose stack at first: Caddy serves React/HTTPS, Spring Boot runs privately behind Caddy, and PostgreSQL and ClamAV each have a separate internal network. This is for the website/backend only. A future coding judge must use an independently isolated worker host; never add arbitrary student-code execution to the site EC2 instance. Start with an x86-64 Linux instance sized for Java, PostgreSQL and ClamAV (around 8 GB RAM is a reasonable initial test configuration; measure before choosing production capacity). Use encrypted EBS storage and AWS Budgets alerts. This is not a high-availability architecture.

1. In your chosen AWS Region, launch an Ubuntu LTS EC2 instance with an encrypted EBS volume and appropriate instance role. Use AWS Systems Manager Session Manager if configured, or restrict SSH (22) strictly to your own IP; allow HTTP/HTTPS (80/443) for the web service. Do not publicly expose 5432, 8080 or 3310. [AWS security group guide](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/creating-security-group.html).
2. Associate a stable public IP and point your staging subdomain at it using Route 53 or your domain registrar. Be aware AWS charges for provisioned infrastructure and public IPs; set budget alerts before launch. Install Docker Engine, the Compose plugin and Git on EC2, then follow the exact deployment commands in section 1.
3. In Amazon SES, verify your sender domain in the chosen Region, configure required DNS records and create SES SMTP credentials. SES sandbox accounts can only send to verified recipients or the mailbox simulator; request production access before serving customers. Use the Region's SMTP endpoint and TLS port 587 in .env. Use SES-specific SMTP credentials, not general AWS access keys. [SES setup](https://docs.aws.amazon.com/ses/latest/dg/getting-started-sending.html).
4. Store database backups off-instance in a private S3 bucket with Block Public Access, encryption, retention and a narrowly scoped EC2 IAM role; never store AWS access keys in the repository. [S3 privacy](https://docs.aws.amazon.com/AmazonS3/latest/userguide/access-control-block-public-access.html) · [S3 encryption](https://docs.aws.amazon.com/AmazonS3/latest/userguide/default-bucket-encryption.html). Schedule backups and test restoration on staging.
5. Monitor EC2 CPU, memory and disk, PostgreSQL health, email delivery and ClamAV readiness. Validate the entire release checklist before directing production DNS.
6. Later, if traffic, reliability or operational needs justify it, migrate PostgreSQL to Amazon RDS in private subnets with encrypted storage, restricted security groups and backups. Set DB_URL/DB_USER/DB_PASSWORD for RDS and revise the Compose configuration; do not simply remove the database container without a verified migration and rollback plan.

**Automated verification:** [CI run 53131234464](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53131234464) passed 18 backend tests, two real browser scenarios, React production build, Docker Compose configuration validation and both container image builds. No AWS resources have been created, billed or deployed. Real AWS staging and production checks remain required.

## 5. Full Pro + Nano staging candidate

The Pro-only checkpoint is preserved above. If you want to stage **both** portals instead, use this verified combined implementation commit after cloning:

```bash
git checkout 152a13065412f5fcc1f7e7eedec0f734808751aa
```

Proceed with the same Docker Compose instructions and provide real staging configuration. [Combined CI run 53134328923](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53134328923) passed **23 backend tests, 3 browser scenarios, the React production build, Compose validation and both Docker image builds**.

Exercise Nano admin authoring/publication, student enrollment, lessons and progress, assessments, certificate eligibility/public verification, curated resources, and internal opportunity review on staging. Use only synthetic data. Actual AWS TLS, SMTP delivery, malware scanning, backups, restoration and release approval have not been verified. The full candidate is ready for staging, not approved for production.

## 6. Nano enhancement staging and judge isolation

[Activity/streaks CI run 53158997607](https://github.com/vikram583135/CodeVantage_Site/actions/runs/53158997607) succeeded for commit `cc2d6766f45442cd6b13edcf94cde0abe599ec78` (backend verification, browser scenarios, React build, Compose validation and both Docker image builds). This is an additional verified checkpoint, not a production rollout. For any newer enhancement candidate, check out the exact final integrated commit only after its own required CI passes. Record that immutable commit and image digests before a staging test; do not deploy a moving development branch.

- The website's default public Caddy route rejects `/api/judge` and `/api/judge/*`. Verify this from outside the VPC; a worker needs a separate private HTTPS ingress restricted to approved worker security group(s), with verified TLS, scoped credentials, no public worker endpoint and no direct backend/database port. Do not enable live judging until the independent runtime and private ingress are reviewed and exercised on synthetic cases.
- A student marking an external video complete is self-reporting. Article engagement is a time-based learning aid, not proof of reading. Do not market these signals as proctored attendance.
- Validate boundary/time-zone behavior of activity streaks; test isolation across student accounts. Validate DSA problem publication and draft privacy, quota/rate-limit behavior, hidden-test secrecy, submission lifecycle, worker failure recovery and code retention/erasure policy when these features are added.
- In staging, record image IDs/digests, test database rollback by restoring from a compatible pre-release backup into a separate environment, and rehearse routing traffic back to the prior compatible application release. Do not run a destructive Flyway rollback on a live database.
- The initial Compose PostgreSQL bootstrap account is also used by the application and Flyway; before broad customer exposure, review the migration to distinct least-privilege app and migration roles using a tested privilege matrix, and restrict operator access. The current template never publishes PostgreSQL but network separation alone does not eliminate the impact of a compromised app account.
- First deploy with the judge disabled. Staging egress, SMTP, malware scanning, backups, CSP and access controls must be checked from the actual deployment; CI builds alone do not establish these properties.

No AWS resources have been provisioned. Full production readiness still requires the owner-controlled staging and release gates above.
