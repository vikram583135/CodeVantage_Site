# CodeWINtage backend — Step 1

A Java 25 / Spring Boot 3.5 Maven service alongside the existing React frontend. It includes PostgreSQL, JPA, validation, Spring Security, Actuator, Flyway database migrations and server-side user accounts. The frontend remains unchanged and its authentication is still a demo; do not use it with real customer credentials yet.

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

## Production gates

The frontend still uses mock auth and must be connected to these endpoints before customer use. Enable COOKIE_SECURE=true under HTTPS, configure reverse proxy, protect credentials, add rate limiting, account verification and password recovery, and complete security and deployment testing before merging for a production release.
