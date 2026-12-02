# SNOP Backend API (vecv-snop-api)

Spring Boot REST service for dealer indent planning: cycle summaries, indent line editing,
and submission of dealer indents inside a SNOP cycle.

- **Group / artifact:** `com.vecv:vecv-snop-api`
- **Branch:** `api/dealer`
- **Runtime:** Java 21, Spring Boot 3.5.16
- **Port:** `8080`

## Tech stack

| Layer      | Choice                                                        |
|------------|---------------------------------------------------------------|
| Framework  | Spring Boot (Web, Data JPA, Validation, Actuator)             |
| Security   | Spring Security OAuth2 Resource Server (stateless JWT)        |
| Database   | PostgreSQL                                                 |
| Build      | Maven (`pom.xml`)                                             |
| Tests      | JUnit 5 + Spring Security Test (`src/test`)                   |

## Getting started

Prerequisites: JDK 21, Maven 3.9+, and access to a PostgreSQL database.

Set `DB_PASSWORD` before starting the application. The connection defaults are
`DB_HOST=10.100.240.34`, `DB_PORT=8000`, `DB_NAME=postgres_temp`, and
`DB_USER=user`; each can be overridden with an environment variable. For
example, in PowerShell:

```powershell
$env:DB_PASSWORD = "<database-password>"
mvn spring-boot:run
```

```bash
# run the service
mvn spring-boot:run

# run the tests
mvn test

# build a runnable jar
mvn clean package
java -jar target/vecv-snop-api-0.0.1-SNAPSHOT.jar
```

## Continuous integration

GitHub Actions runs on pushes, pull requests, and manual dispatch. The workflow
uses Java 21 and PostgreSQL 16, runs `mvn verify` (including the PostgreSQL
decimal-persistence test), and uploads the packaged application JAR as a
seven-day workflow artifact. CI uses disposable database credentials; configure
real database credentials and a non-demo `JWT_SECRET` as environment variables
for any deployed environment.

The schema (`src/main/resources/db/schema.sql`) and seed data
(`seed-data.sql`, `workbook-data.sql`, `auth-seed.sql`) are applied automatically
on startup (`spring.sql.init.mode: always`, `ddl-auto: none`).

### Existing database upgrade: decimal fact values

Before the first startup of this version against an existing database, take a
database backup and run the guarded migration once as a deployment pre-start
step. Supply a PostgreSQL connection URL in `SNOP_DATABASE_URL`:

```powershell
psql "$env:SNOP_DATABASE_URL" -v ON_ERROR_STOP=1 -f src/main/resources/db/migration/V001__fact_values_numeric_18_4.sql
```

The migration changes `fact_planning.value`, `audit_log.old_value`, and
`audit_log.new_value` from `INTEGER` to `NUMERIC(18,4)`. It preserves existing
integer values, skips columns already at the target type, and aborts for missing
columns or unexpected types. It may acquire table locks; test runtime on a
representative database. Re-running it is safe. Do not rely on the regular
`schema.sql` initializer to upgrade existing tables: `CREATE TABLE IF NOT EXISTS`
does not alter their columns. Fresh databases receive the numeric types from
`schema.sql` automatically.

## Configuration

| Property                 | Env var      | Default                                      | Description                   |
|--------------------------|--------------|----------------------------------------------|-------------------------------|
| `server.port`            | —            | `8080`                                       | HTTP port                     |
| `app.auth.jwt-secret`    | `JWT_SECRET` | demo HS256 key (base64)                      | Signing key for bearer tokens |
| `app.auth.token-ttl-minutes` | —        | `10`                                         | Lifetime of tokens issued by `POST /login` |
| `app.auth.dealer-header` | —            | `X-Dealer-Id`                                | Dealer header name            |
| `spring.datasource.url`  | `DB_HOST`, `DB_PORT`, `DB_NAME` | `jdbc:postgresql://10.100.240.34:8000/postgres_temp` | PostgreSQL connection |
| `spring.datasource.username` | `DB_USER` | `user`                                  | PostgreSQL username           |
| `spring.datasource.password` | `DB_PASSWORD` | required                              | PostgreSQL password           |

Set `JWT_SECRET` in any non-local environment; the bundled key is for local demos only.

## Authentication

All endpoints except `/login`, `/actuator/health`, `/actuator/info` and `/error`
require `Authorization: Bearer <jwt>`.

### Getting a token: `POST /login`

```bash
curl -X POST http://localhost:8080/login \
  -H "Content-Type: application/json" \
  -d '{"username": "U-D-GG", "password": "Demo@222"}'
```

Response `200`:

```json
{
  "token": "<hs256 jwt>",
  "tokenType": "Bearer",
  "expiresAt": "2026-10-13T12:34:56Z",
  "userId": "U-D-GG",
  "name": "G. Gupta",
  "roles": ["DEALER"]
}
```

- Credentials are checked against `app_user` (BCrypt `password_hash`); a wrong
  username or password always returns the same `401 ERR_INVALID_CREDENTIALS`.
- Tokens live **10 minutes** (`app.auth.token-ttl-minutes`, backend-only —
  the TTL cannot be changed per request).
- Demo users seeded by `db/auth-seed.sql` (demo only — replace before production):

  | Username | Password | | Username | Password |
  |---|---|---|---|---|
  | `U-D05` | `Demo@123` | | `U-ADM` | `Demo@111` |
  | `U-CNA` | `Demo@456` | | `U-D-GG` | `Demo@222` |
  | `U-CWA` | `Demo@654` | | `U-D-DL` | `Demo@333` |
  | `U-CSA` | `Demo@789` | | `U-D-PN` | `Demo@444` |
  | `U-RN`  | `Demo@987` | | `U-CSM-N` | `Demo@555` |
  | `U-RW`  | `Demo@321` | | `U-CCSM` | `Demo@666` |
  | `U-RS`  | `Demo@159` | | `U-VH-LMD` | `Demo@777` |
  | `U-VH`  | `Demo@753` | | | |
  | `U-ISO` | `Demo@357` | | | |
  | `U-PPC` | `Demo@951` | | | |

- `jwt-token.ps1` still works for out-of-band tokens with any TTL.

### Token behaviour

- Token algorithm: **HS256**, decoded with `app.auth.jwt-secret`
- `roles` claim → granted authorities (`ROLE_*`, default `ROLE_DEALER`)
- `dealer_member_id` claim → dealer identity used for authorization
  (a token may only touch its own dealer's data)
- Failures return a JSON error body (`ERR_UNAUTHENTICATED` / `ERR_FORBIDDEN`)
  with an `X-Request-Id` header

## API reference

### Login

| Method | Path     | Description                                  |
|--------|----------|----------------------------------------------|
| POST   | `/login` | Exchange username/password for a 10-min JWT  |

### Identity

| Method | Path           | Description              |
|--------|----------------|--------------------------|
| GET    | `/users/me`    | Current user from the JWT |

### Cycle summary

| Method | Path                                                    | Description                        |
|--------|---------------------------------------------------------|------------------------------------|
| GET    | `/dealers/{dealerId}/cycles/{cycleId}/summary`          | Aggregated dealer cycle summary    |

### Indent lines

| Method | Path                                                                 | Description                              |
|--------|----------------------------------------------------------------------|------------------------------------------|
| GET    | `/dealers/{dealerId}/cycles/{cycleId}/indent-lines`                  | Paged list of the dealer's indent lines  |
| POST   | `/dealers/{dealerId}/cycles/{cycleId}/indent-lines`                  | Create an indent line                    |
| PUT    | `/dealers/{dealerId}/cycles/{cycleId}/indent-lines/batch`            | Update many cells in one request         |
| PUT    | `/dealers/{dealerId}/cycles/{cycleId}/indent-lines/{lineId}/cells/{periodId}` | Update a single cell            |

### Submission

| Method | Path                                              | Description                          |
|--------|---------------------------------------------------|--------------------------------------|
| GET    | `/dealers/{dealerId}/cycles/{cycleId}/submit-preview` | Validation preview before submitting |
| POST   | `/dealers/{dealerId}/cycles/{cycleId}/submit`     | Submit the cycle's indents           |

### Operations

| Method | Path               | Description |
|--------|--------------------|-------------|
| GET    | `/actuator/health` | Liveness / datasource health          |
| GET    | `/actuator/info`   | Application info                      |

## Project structure

```
src/main/java/com/vecv/snop
├── SnopApplication.java
├── api/            REST controllers, DTOs, error handling
├── config/         Security and JWT configuration
├── domain/         JPA entities + enums
├── repository/     Spring Data JPA repositories
└── service/        Business logic (cycle, indent, submission, identity)
src/main/resources
├── application.yml
└── db/             schema.sql, seed-data.sql, workbook-data.sql, auth-seed.sql
src/test
└── DealerIndentApiTest.java
```

## Repository

- Remote: https://github.com/UST-Automotive/vecv-snop.git
- Active branch: `api/dealer`
