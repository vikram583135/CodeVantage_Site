# CodeWINtage backend — Step 1

A Java 25 / Spring Boot 3.5 Maven service alongside the existing React frontend. This step sets up PostgreSQL, JPA, validation, Spring Security and Actuator. The frontend remains unchanged and its authentication is still a demo; do not use it with real customer credentials yet.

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

Expected response with the database available: `{"status":"UP"}`. All other endpoints are denied until authentication is built.

To run integration tests, leave PostgreSQL running and use the same DB_PASSWORD in your environment:

```sh
mvn verify
```

Optional overrides: DB_URL (JDBC connection string), DB_USER, PORT. The config validates existing schema rather than changing production tables automatically. Never publish credentials; use environment variables. Stop the local database with `docker compose down` (the named volume retains your data).

## Next step

Create persistent accounts with unique emails and securely hashed passwords, database migrations, and server-enforced Nano, Pro and Admin roles. Then implement signup, login and connect React. No account endpoints or payment features are implemented in this step.
