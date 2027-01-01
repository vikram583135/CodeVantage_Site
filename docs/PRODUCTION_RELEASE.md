# CodeWINtage production release gates

This is a **deployment template, not an active production deployment**. Never merge or publish customer access until the checklist is confirmed on a staging environment. Java 25, PostgreSQL 17, HTTPS, SMTP and malware scanning are required for the production profile.

## 1. Deployment instructions (self-hosted Docker Compose)

1. Prepare a Linux server with Docker Engine and Compose v2, Git, and a domain you own. Point the DNS A/AAAA records to the server and allow TCP 80 and 443. Do not expose port 5432, 8080 or 3310.
2. Clone and check out the tested feature branch for staging:

```bash
git clone https://github.com/vikram583135/CodeVantage_Site.git
cd CodeVantage_Site
git checkout feature/backend-foundation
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
- Use a separate staging domain and database with synthetic data. Confirm DNS/TLS. Only Caddy ports 80/443 should be publicly exposed; no direct DB, backend or scanner port.
- Copy deploy/production.env.example to a private, untracked .env. Set strong unique DB credentials and approved SMTP provider credentials in a secret store. Configure SPF/DKIM/DMARC and verified sender domain. Never paste credentials into chat or commit them.
- Build and start: docker compose -f compose.production.yml up -d --build. Inspect health, logs and scanner readiness; verify HTTPS, secure cookies, reverse proxy paths, CSP/asset loading and no public internal ports.
- Provision the initial admin by running the backend once with production,bootstrap-admin profiles and temporary admin credentials through a secure operator mechanism; restart without those credentials/profile. Do not promote public accounts.
- Test email verification and password reset with a real staging mail provider and authorized test mailbox. Review delivery failures, expiry and session invalidation.
- Upload a normal test document plus a standard harmless scanner test fixture in staging. Confirm clean file accepts, known test signature rejects, scanner outage fails closed. No real customer files in staging.

## 3. Security and operations before release
- [ ] Validate rate limiting at multiple IPs through the trusted reverse proxy; implement additional edge limits, quotas and abuse monitoring.
- [ ] Confirm account verification and recovery email delivery; review admin lifecycle and MFA requirements.
- [ ] Check security headers, CSP, session cookie security, role/ownership controls and audit events. Perform a dependency and application security review; resolve critical/high vulnerabilities or document an approved mitigation.
- [ ] Provision encrypted backups with retention and off-host copy. Run deploy/backup.example.sh, verify checksum, and run deploy/restore-drill.example.sh on staging; compare schema/data counts and test recovered application.
- [ ] Configure alerts for /api/health, /api/health/readiness (internal check if exposed), application errors, database disk and scanner availability. Avoid confidential logs and secret leakage.
- [ ] Define retention/quota/deletion policy and customer privacy terms; verify billing/accounting requirements. Manual payment ledger is not an online gateway or statutory tax invoice. Acknowledging receipt is not a legal signature.
- [ ] Review truthful marketing content, mobile layout, accessibility, performance, and all unfinished features before public launch.
- [ ] Test the entire Pro lifecycle end-to-end in staging with separate roles, including declined requests, multi-client isolation, missing or failed email/scanner services, and rollback.
- [ ] Create a release tag and record the last-good image/version/commit, database migration and rollback plan. Review branch diff and latest CI. Merge into master only when these conditions are met and the production rollout is authorized.
- [ ] Verify production health, HTTPS, login and monitoring after rollout; keep previous release available for rollback.

Token and throttle-table records require retention cleanup (e.g., delete expired account_action_tokens and throttle buckets older than two days as part of an approved operational job). Never delete billing, audit or client files without retention approval. Log and investigate failed security events without recording credentials or tokens.
