# Architecture — vecv-snop-api

## Style

A **modular monolith** in the classic Spring Boot layered style, exposing a single REST API over a multi-dimensional planning schema. One deployable JAR, one PostgreSQL database, no messaging, no external service calls.

```
┌────────────────────────────────────────────────────────────┐
│  Clients: Dealer UI / Postman / curl (Bearer JWT)          │
└──────────────────────────┬─────────────────────────────────┘
                           │ HTTPS :8080
┌──────────────────────────▼─────────────────────────────────┐
│  api/          Controllers (5) + DTO records + errors      │
│  config/       SecurityConfig, JwtSecretKey                │
├────────────────────────────────────────────────────────────┤
│  service/      Identity - CycleContext - IndentRead - Token│
│                IndentCommand - Submission - Idempotency    │
├────────────────────────────────────────────────────────────┤
│  repository/   25 Spring Data JPA repos (derived queries)  │
├────────────────────────────────────────────────────────────┤
│  domain/       25 entities + 5 enums (flat string IDs)     │
└──────────────────────────┬─────────────────────────────────┘
                           │ JDBC
┌──────────────────────────▼─────────────────────────────────┐
│  PostgreSQL: 29 tables (schema.sql + seed on startup)      │
│  fact_planning · workflow_run/task · dimension_member …    │
└────────────────────────────────────────────────────────────┘
```

## Package structure

```
com.vecv.snop
├── SnopApplication.java          # entry point
├── api
│   ├── DealerCycleController     # GET /summary
│   ├── IdentityController        # GET /users/me
│   ├── IndentLineController      # list / fert-options / add / batch / single-cell
│   ├── LoginController           # POST /login (permitAll, the only unauthenticated business endpoint)
│   ├── SubmissionController      # submit-preview / submit
│   ├── dto                       # record-only DTOs (CycleDtos, IndentDtos, SubmissionDtos, IdentityDtos, LoginDtos)
│   └── error                     # ApiError, ApiException (factories), GlobalExceptionHandler
├── config
│   ├── SecurityConfig            # JWT decoder, filter chain, BCryptPasswordEncoder, 401/403 JSON handlers
│   └── JwtSecretKey              # shared app.auth.jwt-secret -> SecretKeySpec bytes
├── domain                        # 25 JPA entities + 5 enums (no relationship annotations)
├── repository                    # 25 JpaRepository interfaces (derived queries only)
└── service                       # business logic + CycleContext record (see Services.md)
```

Resources:
```
resources
├── application.yml               # datasource, JPA, sql init, jwt secret, port
├── application-dev.yml           # appends dev-reopen-task.sql
└── db
    ├── schema.sql                # 29 tables DDL (idempotent)
    ├── seed-data.sql             # demo master data (VECV, Aug-2026 cycle)
    ├── workbook-data.sql         # RBAC/audit workbook data
    ├── auth-seed.sql             # BCrypt password_hash backfill for demo login users
    ├── dev-reopen-task.sql       # reopen tasks for local writes
    └── test-reset.sql            # DROP tables (for a test harness)
```

## Layer responsibilities & rules

| Layer | Allowed to depend on | Notes |
|---|---|---|
| `api` | `service`, `api.dto`, `api.error`, Spring Web/Security | Controllers are thin: authorize, validate paging, delegate, map status codes |
| `service` | `repository`, `domain`, `api.dto`, `api.error` | All business rules; `@Transactional` boundaries live here |
| `repository` | `domain` | No logic |
| `domain` | JPA API only | Anemic; no behavior |
| `config` | Spring Security | Cross-cutting |

Forbidden/absent patterns: no controllers calling repositories directly, no business logic in entities, no `@Autowired` field injection (constructor injection everywhere), no Lombok (plain getters/setters/records).

## Key architectural decisions

1. **Flat string-ID domain model** — entities never map relationships; services join by ID. Flexible for the multi-dimensional schema (same member table holds dealers, products, clusters…) at the cost of N+1 lookups (mitigated by `LoadedCycle.productCache`).
2. **Single fact table (`fact_planning`) for all values** — reference facts use `workflow_run_id IS NULL`; editable facts are run-scoped. Deterministic fact IDs for API-created rows: `cycleId::measure::productId::periodId`.
3. **Custom table-driven workflow engine** — no BPMN. `workflow_run` = cycle instance, `workflow_task` = work item with status/cutoff/`@Version`; transitions in service code (only dealer submit implemented).
4. **Read model assembly per request** — `IndentReadService.load()` eagerly fetches combinations, cells, reference facts, previous-run cells into `LoadedCycle`; everything else is pure in-memory computation (trends, rollups, paging, sorting). No caching layer; each request re-reads.
5. **Optimistic concurrency end-to-end** — JPA `@Version` on facts/tasks + client-supplied `expectedVersion`; conflicts → 409. Batch endpoint returns per-cell results (HTTP 207).
6. **In-memory idempotency** — `IdempotencyStore` (ConcurrentHashMap) for add-line and submit POSTs keyed by client `Idempotency-Key` header.
7. **Dealer-scope security in code** — every endpoint calls `IdentityService.authorize(jwt, dealerId)`; JWT `dealer_member_id` claim must equal path dealer (admins bypass only without a claim). Method security is enabled but unused.
8. **Uniform error envelope** — `ApiError` record with errorCode/category/retryable/requestId + `X-Request-Id`/`X-Error-Code` headers; `ApiException` factories encode status/category pairs; `GlobalExceptionHandler` maps framework exceptions.
9. **Schema owned by SQL, not Hibernate** — `ddl-auto:none`, `spring.sql.init.mode:always` applies idempotent DDL+seed at startup (dev profile reopens tasks).
10. **Business time zone pinned** — all cutoffs/deadlines evaluated in `Asia/Kolkata`.

## Data flow examples

### Read: GET /indent-lines
```
Controller → authorize(jwt, dealer)
CycleContextService.resolve → dealer + run + task + buckets + periods + writable
IndentReadService.load → ACTIVE combinations
                       + run-scoped DomDealerIndent facts (dealer filter)
                       + reference facts (run IS NULL, 12 measures)
                       + previous run + its cells + period map by sequence
Filter (search) → assemble IndentLine per combination (parse product attrs,
                  stock breakdown, trends L3/L6/L12/LYSM, cells w/ editable flag)
Sort → in-memory page → IndentLinePage
```

### Read: GET /indent-lines/fert-options
```
Controller → authorize(jwt, dealer)
CycleContextService.resolve → writable flag becomes FertOptions.canAddFert
PlanningCombinationRepository.findByDim2Member → set of ACTIVE product ids
DimensionMemberRepository.findByDimensionAndLevel(PRODUCT, LVL-FERT)
  → drop inactive, apply search, sort by fertCode
  → FertOption { productMemberId, product, canAdd = id not in ACTIVE set }
```

### Write: PUT /batch
```
authorize → resolve → requireWritable (409 guards) → load (snapshot versions)
for each cell: resolve product from lineId → period editable check →
               version vs snapshot → PendingWrite or RejectedCell
saveAndFlush each valid fact (create with deterministic factId or update)
→ 200 (all saved) or 207 (mixed)
```

### Submit: POST /submit
```
authorize → idempotency replay → resolve → taskId match → version check →
state checks (submitted/closed/locked/window) → task.status=SUBMITTED,
submittedAt=today(IST) → saveAndFlush → remember(idempotency) → SubmitResult
```

## BPMN/workflow interaction flow (custom engine)

```
Central Planning seeds:
  workflow_run (OPEN) + time_buckets + workflow_task per dealer (OPEN, cutoff)
                              │
Dealer API operates on one (dealer, run) task:
  read grid → edit cells → preview → submit (task → SUBMITTED)
                              │
Downstream (other services/teams, out of scope here):
  CSM/RSM/VH/ISO tasks consume rolled-up measures;
  run_contribution folds child runs into master; run → CLOSED
```

## Deployment & runtime

- Single JAR (`spring-boot:run` / `java -jar`), port 8080, stateless (scale horizontally except idempotency store caveat).
- DB migrations = startup SQL (idempotent); no migration history table.
- Health: `/actuator/health` (DB ping), `/actuator/info`.
- Profiles: default (seeded demo state), `dev` (reopen tasks).
- Repo: github.com/UST-Automotive/vecv-snop.git, branch `api/dealer`.

## Extension points (where new code should go)

| Change | Location |
|---|---|
| New endpoint | Controller in `api` + method in existing or new `@Service` |
| New measure/reference column | Constant + logic in `IndentReadService`; seed measure rows |
| Surface addable products in a picker | `IndentReadService.fertOptions` (already exposed as `GET .../indent-lines/fert-options`) |
| CSM/RSM flow endpoints | Reuse `CycleContextService` with different `task_scope_level`; parameterize `DEALER_TASK_SCOPE` |
| Notifications on submit | `SubmissionService.submit` after saveAndFlush |
| Durable idempotency | Replace `IdempotencyStore` with DB table |
| Real IdP | `SecurityConfig.jwtDecoder` → `JwtDecoders.fromIssuerLocation` |
| Audit trail | Write `audit_log` in `IndentCommandService` on value change |
