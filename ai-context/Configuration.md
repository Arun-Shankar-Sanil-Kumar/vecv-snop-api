# Configuration — vecv-snop-api

Sources: `src/main/resources/application.yml` (base) and `application-dev.yml` (dev profile). No `application.properties`. Spring Boot 3.5.16 defaults apply elsewhere.

---

## application.yml

### Application
```yaml
spring.application.name: vecv-snop-api
```

### Datasource (PostgreSQL)
```yaml
spring.datasource:
  url: jdbc:postgresql://${DB_HOST:10.100.240.34}:${DB_PORT:8000}/${DB_NAME:postgres_temp}
  username: ${DB_USER:user}
  password: ${DB_PASSWORD:ust_auds_2026}      # ⚠ default password committed — override via env
  driver-class-name: org.postgresql.Driver
```
Env overrides: `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`.
(A commented-out alternative URL references `postgres_qa postgres_Dev_Temp`; the active yml default is `postgres_temp`, which matches the README. `postgres_qa` was the default in earlier revisions — trust the yml, not this file or git history.)

⚠ **Secret handling:** `DB_PASSWORD` and `JWT_SECRET` have plaintext defaults in the repo. Treat as demo values; production must inject env vars (password) and rotate the JWT key.

### JPA
```yaml
spring.jpa.hibernate.ddl-auto: none      # schema owned by db/schema.sql
spring.jpa.open-in-view: false           # no lazy loads outside transactions
```

### SQL init (schema + seed on every startup)
```yaml
spring.sql.init.mode: always
  schema-locations: classpath:db/schema.sql
  data-locations:   classpath:db/seed-data.sql, classpath:db/workbook-data.sql, classpath:db/auth-seed.sql
```
Idempotent (`IF NOT EXISTS` / `ON CONFLICT DO NOTHING`) so restarts are safe. No Flyway/Liquibase.
`auth-seed.sql` backfills BCrypt `password_hash` values for the demo login users (`UPDATE ... WHERE password_hash IS NULL`).

### Jackson
```yaml
spring.jackson.default-property-inclusion: non_null   # omit nulls in responses
spring.jackson.serialization.write-dates-as-timestamps: false  # ISO-8601 strings
```

### Server
```yaml
server.port: 8080
```

### Actuator
```yaml
management.endpoints.web.exposure.include: health,info
```

### App-specific
```yaml
app.auth:
  dealer-header: X-Dealer-Id              # legacy header name (not used in current auth path; JWT claim is used)
  jwt-secret: ${JWT_SECRET:dmVjdi1zbm9wLWRlbW8tc2lnbmluZy1rZXktMzItYnl0ZXMhIQ==}
  token-ttl-minutes: 10                   # lifetime of POST /login tokens; backend-only, never client-settable
```
`jwt-secret` is base64-decoded if possible, else used as raw UTF-8 bytes (see `config/JwtSecretKey`, used by both `SecurityConfig.jwtDecoder` and `TokenService`). HS256 HMAC key. Default decodes to `vev-snop-demo-signing-key-32-bytes!!`.

---

## application-dev.yml (profile `dev`)

```yaml
spring.sql.init.data-locations:
  classpath:db/seed-data.sql,
  classpath:db/workbook-data.sql,
  classpath:db/auth-seed.sql,
  classpath:db/dev-reopen-task.sql
```
`dev-reopen-task.sql` sets **all** `workflow_task` rows to `status='OPEN'`, `submitted_at=NULL`, `cutoff_date='2099-12-31'` so write endpoints (add line / save cell / batch / submit) can be exercised for any dealer.
Run with: `--spring.profiles.active=dev` (or `java -jar ... --spring.profiles.active=dev`).

Default (no profile) keeps seeded task states — useful for verifying read-only / conflict behavior.

---

## Environment variable summary

| Variable | Purpose | Default in repo |
|---|---|---|
| `DB_HOST` | PostgreSQL host | 10.100.240.34 |
| `DB_PORT` | PostgreSQL port | 8000 |
| `DB_NAME` | Database name | postgres_temp |
| `DB_USER` | Username | user |
| `DB_PASSWORD` | Password | (committed default — override!) |
| `JWT_SECRET` | HS256 signing key (base64 or raw) | committed demo key — override! |

---

## Runtime constants (hardcoded in code)

| Constant | Value | Where |
|---|---|---|
| Business time zone | `Asia/Kolkata` | `CycleContextService.BUSINESS_ZONE` |
| Dealer task scope level | `"Dealer"` | `CycleContextService.DEALER_TASK_SCOPE` |
| Editable measure | `DomDealerIndent` | `IndentReadService.MEASURE_DEALER_INDENT` |
| FERT product level | `LVL-FERT` | `IndentReadService.FERT_LEVEL` |
| JWT dealer claim | `dealer_member_id` | `IdentityService.CLAIM_DEALER` |
| Dealer member level (sets login claim) | `LVL-DOM-DEAL` | `TokenService.DEALER_LEVEL` |
| Login fallback role | `DEALER` | `TokenService.DEFAULT_ROLE` |
| Admin roles | `SNOP_ADMIN`, `ADMIN` | `IdentityService.authorize` |
| Default tenant for new combinations | `VECV` | `IndentCommandService.tenantFor` |
| Max page size | 500 | `IndentLineController` |

---

## Startup behavior checklist

1. Flyway/Liquibase: **not used**.
2. `schema.sql` creates 29 tables if missing (plus idempotent `ALTER TABLE app_user ADD COLUMN IF NOT EXISTS password_hash`).
3. `seed-data.sql` + `workbook-data.sql` insert reference + demo rows (skips existing); `auth-seed.sql` backfills demo login password hashes.
4. Hibernate validates mapping implicitly against existing schema (no generation).
5. App listens on 8080; `/actuator/health` reachable without auth.

## Known config quirks for AI

- `app.auth.dealer-header` is **vestigial** — dealer scoping uses the JWT claim, not this header.
- `DB_NAME` has changed across branches (`postgres_qa`, `postgress_Dev_1`, now `postgres_temp`) — the yml is the source of truth, and its current value is an uncommitted local edit.
- SQL init runs on **every** startup in all profiles (mode: always) — keep all SQL idempotent.
- Idempotency store is in-memory: horizontal scaling or restarts lose replay protection.
