# Dependencies — vecv-snop-api

Source: `pom.xml` (parent: `spring-boot-starter-parent` 3.5.16, Java 21, UTF-8).

Artifact: `com.vecv:vecv-snop-api:0.0.1-SNAPSHOT`

## Spring Framework

| Dependency | Purpose | Usage in project | Impact if modified |
|---|---|---|---|
| `spring-boot-starter-web` | REST MVC, embedded Tomcat | 4 `@RestController`s, DTO serialization, `GlobalExceptionHandler` (`@RestControllerAdvice`) | Core of all HTTP behavior; removing breaks the API entirely |
| `spring-boot-starter-data-jpa` | JPA/Hibernate + Spring Data repositories | 21 `JpaRepository` interfaces; entities map 1:1 to `schema.sql` tables; `open-in-view:false`, `ddl-auto:none` | All persistence; changing requires repository/entity rework |
| `spring-boot-starter-validation` | Bean Validation (Jakarta) | `@Valid` on request bodies; `@NotBlank/@NotNull/@Min/@NotEmpty` in `IndentDtos`, `SubmissionDtos`; mapped to 422 by exception handler | Request validation and 422 responses |
| `spring-boot-starter-actuator` | Health/info endpoints | Only `/actuator/health` and `/actuator/info` are exposed and permitAll | Monitoring probes would 404/401 |

## Security

| Dependency | Purpose | Usage | Impact |
|---|---|---|---|
| `spring-boot-starter-security` | Authentication/authorization filter chain | `SecurityConfig`: stateless sessions, CSRF off, method security enabled, custom 401/403 JSON handlers | All endpoints protected; changes affect auth semantics |
| `spring-boot-starter-oauth2-resource-server` | JWT bearer validation | `NimbusJwtDecoder` (HMAC HmacSHA256 with `app.auth.jwt-secret`); `JwtAuthenticationConverter` maps `roles` claim → `ROLE_*` authorities, default `ROLE_DEALER` | Token validation & role mapping; the app never issues tokens (see `jwt-token.ps1` helper) |

## Database

| Dependency | Purpose | Usage | Impact |
|---|---|---|---|
| `org.postgresql:postgresql` (runtime) | PostgreSQL JDBC driver | Datasource `jdbc:postgresql://…` from env vars | Requires PostgreSQL; no other DB supported/tested |

## Test

| Dependency | Scope | Purpose | Notes |
|---|---|---|---|
| `spring-boot-starter-test` | test | JUnit 5, Spring Boot test, MockMvc, AssertJ | **No test sources currently exist in `src/test`** |
| `spring-security-test` | test | `jwt()` request post-processors etc. | Unused so far |

## Build plugins

| Plugin | Purpose |
|---|---|
| `spring-boot-maven-plugin` | Repackaged executable jar (`java -jar target/vecv-snop-api-0.0.1-SNAPSHOT.jar`) |

## Notably absent (important for expectations)

- **No Flowable/Camunda/BPMN** — workflow is modeled with plain tables (`workflow`, `workflow_run`, `workflow_step`, `workflow_task`) driven by service code.
- **No messaging** (Kafka/RabbitMQ), **no cloud SDKs** (AWS/Azure), **no Feign/WebClient**, **no caching**, **no Flyway/Liquibase** (plain `spring.sql.init`), **no Redis**.
- Idempotency is an **in-memory** map, not a DB table or Redis.

## Environment variables consumed

- `DB_HOST` (default 10.100.240.34), `DB_PORT` (8000), `DB_NAME` (postgres_temp), `DB_USER` (user), `DB_PASSWORD` (default present in yml — treat as secret, override always)
- `JWT_SECRET` (HS256 key; default demo key committed in yml — must be overridden outside local)
