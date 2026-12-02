# Complete AI Context — vecv-snop-api

> Read this document alone to understand ~90% of the application without opening the source code.
> Companion deep-dives: ProjectOverview · Dependencies · APIs · Services · Repositories · DomainModel · DatabaseSchema · BPMNProcesses · Configuration · Security · Integrations · TestCoverage · Architecture (all in `ai-context/`).

---

# Executive Summary

`vecv-snop-api` (com.vecv:vecv-snop-api, v0.0.1-SNAPSHOT) is a **Spring Boot 3.5 / Java 21 REST backend for dealer indent planning** in VE Commercial Vehicles' (VECV) monthly Sales & Operations Planning (S&OP) process. In plain business terms: authenticated **dealers** open their current planning **cycle**, see a grid of eligible truck/bus **products** with reference data (stock, orders, pipeline, sales trends), type in how many vehicles they want per week/month (their **indent**), and **submit** it before a deadline. Submitted demand rolls up to Cluster/Region/Vertical managers (downstream steps are data-modeled but not exposed by this API).

It is a single stateless monolith: PostgreSQL (29 tables, seeded at startup), JWT (HS256) auth, JPA with a flat string-ID domain model, one central fact table for all numbers, and a **custom table-driven workflow engine** (no BPMN/Flowable). There are zero external service calls, zero messaging, and — currently — **zero automated tests**.

---

# Project Purpose

- **Domain:** Automotive S&OP — domestic dealer demand collection (first step of the ladder Dealer → CSM → RSM → VH → ISO).
- **Users:** Dealers (primary, implemented), CSM/RSM/VH/ISO planners (modeled in data only).
- **Core job:** let a dealer view, edit, and submit their `DomDealerIndent` quantities per FERT product × planning period inside a time-boxed cycle, with optimistic locking, idempotent submission, and strict dealer-scope security.
- **Origin:** generated from `docs/seed2.sql` reference schema; branch `api/dealer`.

---

# High Level Architecture

```
Client (UI/Postman, Bearer JWT)
  → api/  (5 controllers, record DTOs, GlobalExceptionHandler)
  → service/ (Identity, CycleContext, IndentRead, IndentCommand, Submission, Idempotency)
  → repository/ (25 Spring Data JPA repos, derived queries only)
  → domain/ (25 entities + 5 enums, NO JPA relationships — string IDs)
  → PostgreSQL (schema.sql + seed-data.sql + workbook-data.sql applied every startup)
```

- **Tech:** Spring Boot 3.5.16 (Web, Data JPA, Validation, Security, OAuth2 Resource Server, Actuator), PostgreSQL, Maven, port 8080, `ddl-auto:none`, `open-in-view:false`, business timezone Asia/Kolkata.
- **Workflow:** custom tables (`workflow_run` = cycle, `workflow_task` = work item with status/cutoff/@Version) — no BPMN engine.
- **Numbers:** everything numeric lives in `fact_planning`; reference facts have `workflow_run_id IS NULL`, editable indents are run-scoped with measure `DomDealerIndent`.
- **Concurrency:** JPA `@Version` + client `expectedVersion` (409 on mismatch); batch endpoint returns per-cell accept/reject (HTTP 207).
- **Idempotency:** in-memory map keyed `operation|dealer|cycle|key` for POST add-line and POST submit.
- **Security:** stateless HS256 JWT resource server; `dealer_member_id` claim must equal path `{dealerId}` (admins bypass only when claim absent).

---

# Controllers (api/)

| Controller | Base path | Endpoints |
|---|---|---|
| **LoginController** | `/login` | `POST /login` → LoginResponse (BCrypt check against `app_user.password_hash`, mints a 10-min HS256 token; permitAll) |
| **IdentityController** | `/users` | `GET /me` → CurrentUser (userId, displayName, dealerMemberId, dealerCode/Name, roles) |
| **DealerCycleController** | `/dealers/{dealerId}/cycles/{cycleId}` | `GET /summary` → DealerCycleSummary (status DRAFT/SUBMITTED/LOCKED/CLOSED, closesAt, lines, monthly totals, blankLines, permissions, taskId, version) |
| **IndentLineController** | `/dealers/{dealerId}/cycles/{cycleId}/indent-lines` | `GET /` (paged list, search, sort, includeReference, collapsedGroups) · `GET /fert-options` (active FERT catalog annotated with per-dealer `canAdd`) · `POST /` (add FERT line, `Idempotency-Key` header, 201) · `PUT /batch` (multi-cell, 200/207) · `PUT /{lineId}/cells/{periodId}` (single cell) |
| **SubmissionController** | `/dealers/{dealerId}/cycles/{cycleId}` | `GET /submit-preview` (READY/HAS_WARNINGS/BLOCKED + warnings + totals) · `POST /submit` (taskId + expectedVersion + Idempotency-Key) |

All business endpoints first call `IdentityService.authorize(jwt, dealerId)` (403 `ERR_DEALER_SCOPE` on dealer mismatch); `/login` is the exception. DTO records grouped in `api/dto/{Identity,Login,Cycle,Indent,Submission}Dtos`. Errors: uniform `ApiError` JSON `{errorCode, category, retryable, message, requestId, fieldErrors}` with `X-Request-Id`/`X-Error-Code` headers via `GlobalExceptionHandler` (422 ERR_VALIDATION, 400 ERR_BAD_REQUEST/ERR_BAD_PAGING, 409 ERR_OPTIMISTIC_LOCK/ERR_VERSION_CONFLICT/…, 404, 500 ERR_INTERNAL). PDR/permitAll: only `/actuator/health`, `/actuator/info`, `/error`.

---

# Services (service/)

- **CycleContextService** — the "engine." `resolve(dealerId, cycleId)` loads dealer (404 if missing/inactive), run, dealer-scoped task (`task_scope_level="Dealer"`), ordered time buckets + periods; computes `closesAt` = cutoff end-of-day Asia/Kolkata and `writable` = run OPEN && task OPEN && now ≤ closesAt. `requireWritable` throws 409s: ERR_CYCLE_CLOSED / ERR_TASK_SUBMITTED / ERR_TASK_LOCKED / ERR_WINDOW_CLOSED.
- **IdentityService** — `currentUser` (JWT claims + dealer enrichment), `authorize` (dealer-claim match or null-claim ADMIN/SNOP_ADMIN), `dealerIdOf`.
- **IndentReadService** (~680 lines, the read model) — `summary`, **`fertOptions`** (active FERT catalog minus the dealer's ACTIVE combinations, per-item `canAdd`, sorted by fertCode — the only way to discover addable products), `list` (in-memory search/sort/page), `load` → **LoadedCycle** cache (ACTIVE combinations, run-scoped `DomDealerIndent` cells + versions, reference facts for 12 measures with run IS NULL, previous run cells aligned by bucket sequence, product member cache), `totals` (weekly→month rollup with "(W1-W4)" labels + blankLines), `recipient` (parent org name), `line` assembly (stock aging breakdown, LivePO/opening, pipeline, offtake+retail trends L3/L6/L12/LYSM, lastCycle, editable cells), product parsing (tonnage regex, fuel/application/AC from name+attributes), `lineId="line-"+productCode`, `resolveProductFromLineId`.
- **IndentCommandService** — `saveCell` (create if absent with expectedVersion=0 & deterministic factId `cycle::DomDealerIndent::product::period`, else version-checked update), `batch` (snapshot version validation per cell → saved[]/rejected[], 207 on partial), `addLine` (idempotent; FERT + active checks 422; duplicate ACTIVE combination 409 ERR_LINE_EXISTS; creates/reactivates PlanningCombination with inherited tenant, default "VECV" — **writes no fact rows, so the new line's cells are null until saved**). Guards: requireWritable + bucket editable/not locked (ERR_PERIOD_NOT_IN_CYCLE 422, ERR_CELL_LOCKED 409).
- **SubmissionService** — `preview` (warnings LINES_WITHOUT_ENTRY; status BLOCKED if not submittable), `submit` (idempotent; checks ERR_TASK_MISMATCH/ERR_VERSION_CONFLICT/ERR_ALREADY_SUBMITTED/ERR_CYCLE_CLOSED/ERR_TASK_LOCKED/ERR_WINDOW_CLOSED; sets task SUBMITTED + submittedAt=today IST).
- **IdempotencyStore** — ConcurrentHashMap replay/remember; not durable, single-node.

Key constants: `MEASURE_DEALER_INDENT="DomDealerIndent"`, `FERT_LEVEL="LVL-FERT"`, `DEALER_TASK_SCOPE="Dealer"`, `BUSINESS_ZONE=Asia/Kolkata`, JWT claim `dealer_member_id`, admin roles `SNOP_ADMIN|ADMIN`.

---

# Repositories (repository/)

25 interfaces, **derived queries only** (no @Query/native SQL). Active:
- **FactPlanningRepository** — run+measure list; run-IS-NULL + measures-in + market (reference facts); single-cell lookups (upsert).
- **DimensionMemberRepository** — findById; findByCodeAndLevel (lineId→FERT); findByDimensionAndLevel (FERT catalog for /fert-options); findByParent/Code (unused).
- **WorkflowTaskRepository** — `findByWorkflowRunIdAndScopeDim1MemberAndTaskScopeLevel` (the dealer-task lookup).
- **WorkflowRunRepository** — findByWorkflowId (previous-run discovery).
- **TimeBucketRepository** — findByWorkflowRunIdOrderBySequenceAsc.
- **PlanningCombinationRepository** — findByDim2Member (dealer's lines).
- **TimePeriodRepository** — findById; findByParentPeriodId (unused). **MeasureRepository** — findByMeasureType (unused).

Pure CRUD: Tenant, Dimension, DimensionLevel, MeasureDimension, MeasureOperator, Scenario, PlanningHorizon, HorizonBucket, CycleType, CycleFlow, Workflow, WorkflowVersion, WorkflowStep, RunContribution. Tables `tenant_dimension_slot`, `reason_code`, `role_permission`, `audit_log` have no entities/repos (SQL-only); `app_user`/`role`/`user_role` do have entities but are used only by the login path.

Warnings: list endpoints page **in memory**; N+1 products mitigated only by LoadedCycle cache; no DB locks (optimistic only).

---

# Domain Models (domain/)

Flat JPA entities (string IDs, getters/setters, no relationships):

- **Multi-dim core:** `Tenant`, `Dimension`, `DimensionLevel`, `DimensionMember` (universal member: dealers/products/clusters with self-parent hierarchy + attributes text), `Measure` (catalog incl. DERIVED ops metadata), `MeasureDimension` (composite PK slots), `MeasureOperator`, `Scenario`, `TimePeriod` (grain enum, parent→month), `PlanningHorizon`, `HorizonBucket` (composite PK), **`PlanningCombination`** (product×dealer eligibility = "lines"; status ACTIVE/PROPOSED/RETIRED).
- **Workflow:** `CycleType`, `CycleFlow`, `Workflow`, `WorkflowVersion`, `WorkflowStep` (step metadata: role, writes_measure, scopes, cutoff_offset_days), **`WorkflowRun`** (cycle instance; flow MASTER/DOMESTIC/COCO/IB/IS/RUSH; status OPEN/CLOSED; @Version), **`WorkflowTask`** (work item; scope member; status OPEN/SUBMITTED/EXPIRED/IN_PROGRESS/CANCELLED; cutoff_date; submitted_at; @Version), `RunContribution` (child→master rollup, unused).
- **Facts:** **`FactPlanning`** — PK fact_id, workflow_run_id (NULL=reference), scenario_id, measure_id, period_id, dim1_product, dim2_market, value, @Version, @PrePersist/@PreUpdate updatedAt. Unique cell constraint `(run, scenario, measure, period, product, market)`.
- **Enums:** CombinationStatus(3), Grain(4), RunFlow(6), RunStatus(2), TaskStatus(5).

---

# Database Schema

PostgreSQL, 29 tables, **no FK constraints**, no Flyway/Liquibase — `schema.sql` (`CREATE TABLE IF NOT EXISTS` + indexes) + idempotent seeds run at every startup (`spring.sql.init.mode: always`).

Groups: governance (tenant, app_user, role, user_role, role_permission, reason_code, audit_log, tenant_dimension_slot — SQL-only, no entities); multi-dim (dimension, dimension_level, dimension_member, measure×3, scenario, time_period, planning_horizon, horizon_bucket, planning_combination); workflow (cycle_type, cycle_flow, workflow, workflow_version, workflow_step, workflow_run, workflow_task, run_contribution, time_bucket); facts (fact_planning).

Key indexes: fact_planning (run,measure) / (measure,market,product) / (period); workflow_task (run,scope_member,level); time_bucket (run,sequence). Optimistic locking columns on fact_planning, workflow_task, workflow_run.

Seed demo (Aug 2026): tenant VECV; 28 members (Sharma/Khanna/Pune dealers, 4 FERT products, COCO/IB/IS orgs); 46 measures (DomDealerIndent + reference Offtake/Retail/stock/pipeline + DERIVED trends); 4 scenarios; horizons PH-ROLL (4 weeks+2 months) etc.; workflows WF-DOMESTIC/COCO/IB/IS/RUSH with 14 steps; runs RUN-AUG-MASTER + DOM/COCO/IB/IS + 3 RUSH + SEP-MASTER; 6 buckets for RUN-AUG-DOM (PW1-4, M09, M10); tasks TK-D-SHARMA/KHANNA/PUNE (OPEN, cutoff 2099-12-31) + TK-CSM-N + TK-COCO-KAP; DomDealerIndent cells + reference facts for the three dealers; RBAC workbook users/roles/permissions.

Dev profile appends `dev-reopen-task.sql` (all tasks OPEN, cutoff 2099-12-31) for write testing. `test-reset.sql` drops app tables (reserved for a test harness).

---

# BPMN Processes

**None.** No BPMN XML, no Flowable/Camunda. The workflow is a custom table-driven state machine (see BPMNProcesses.md for the full mapping). Business flow encoded:

```
Central Planning opens cycle: workflow_run(OPEN) + time_buckets + workflow_task per dealer(OPEN, cutoff)
        ↓
Dealer: GET summary → GET indent-lines → (GET fert-options → POST indent-lines | PUT cells) → GET submit-preview → POST submit
        ↓
workflow_task.status := SUBMITTED (only transition implemented in code)
        ↓
[Out of API scope] CSM/RSM/VH/ISO ladder (steps DS-2..DS-4 etc.), run_contribution rollups, run → CLOSED
```

Process definition = workflow + workflow_version + workflow_step rows (e.g. WF-DOMESTIC: DS-1 Dealer→DS-2 CSM→DS-3 RSM→DS-4 VH, cutoff offsets 15/18/20/22 days). Instance = workflow_run. User task = workflow_task. Deadline checked on demand (no timers/jobs — EXPIRED set externally). Guards implemented in `requireWritable` + submit checks. Cutoffs in Asia/Kolkata.

---

# Configuration

- `application.yml`: datasource `jdbc:postgresql://${DB_HOST:10.100.240.34}:${DB_PORT:8000}/${DB_NAME:postgres_temp}` (user/password from env with committed defaults — override!), `ddl-auto:none`, `open-in-view:false`, sql.init always (schema + seed + workbook + auth-seed), Jackson non_null + ISO dates, port 8080, actuator health/info only, `app.auth.jwt-secret` (${JWT_SECRET, committed demo base64 key}), vestigial `dealer-header: X-Dealer-Id`.
- `application-dev.yml`: appends `dev-reopen-task.sql` to data-locations.
- Env vars: DB_HOST/DB_PORT/DB_NAME/DB_USER/DB_PASSWORD/JWT_SECRET.
- Hardcoded: business zone Asia/Kolkata, measure `DomDealerIndent`, level `LVL-FERT`, task scope `"Dealer"`, claim `dealer_member_id`, max page 500, default tenant VECV.

---

# Security

Stateless OAuth2 resource server, HS256 symmetric JWT (NimbusJwtDecoder, secret base64-or-raw). No sessions, no CSRF, no method-level annotations used (though @EnableMethodSecurity is on). Authorities from `roles` claim → `ROLE_*`, default `ROLE_DEALER`. **Authorization:** every business endpoint calls `IdentityService.authorize` — token `dealer_member_id` must equal `{dealerId}`; admin bypass (SNOP_ADMIN/ADMIN) only when the claim is null. Cycle access additionally requires a Dealer-scoped workflow_task. 401/403 return JSON `ApiError` with X-Request-Id. Role/permission tables exist in DB but are not enforced at runtime. Token minting for dev: `jwt-token.ps1`. Production gaps to note: secret in repo, no CORS config, no rate limiting, no JWKS.

---

# Integrations

**Zero runtime integrations** — no REST clients, Feign, WebClient, Kafka, cloud SDKs, email, or BPMN calls. Inbound seams: (1) Bearer JWTs from an external IdP sharing the HS256 secret (jwt-token.ps1 as dev stand-in); (2) reference data pre-loaded into `fact_planning` (run IS NULL) by seed/ETL — upstream systems implied by measure.source: SAP (members), ECC offtake, DBM retail, OLAP stock/pipeline/PO, data-science forecast, finance ABP. Outbound: none — submit only flips local task status. Latent (data-only): run_contribution consolidation, DERIVED measure engine, audit_log writes, SSO/RBAC sync, downstream step portals.

---

# Test Coverage

**None — `src/test` does not exist** (README references a missing DealerIndentApiTest). Test deps (spring-boot-starter-test, spring-security-test) and assets (test-reset.sql, dev profile, jwt-token.ps1, Postman collection, deterministic seed fixtures) are ready. Critical untested P0 areas: saveCell versioning, all submit conflict branches, requireWritable matrix, authorize matrix; then totals/trend/previousRun math, batch 207 behavior, idempotency replay, optimistic-lock 409, validation/error envelopes, security 401/403. Recommended: @SpringBootTest + MockMvc + real PostgreSQL using test-reset.sql as schema pre-step and seed fixtures (RUN-AUG-DOM, TK-D-SHARMA, P-FERT-TIP), plus pure unit tests for trend/comparator/parsing/IdempotencyStore.

---

# Business Flows

**Happy path (dealer submits an August 2026 indent):**
1. Dealer logs in via IdP → JWT with `dealer_member_id: D-DLR-SHARMA`, roles ["DEALER"].
2. `GET /dealers/D-DLR-SHARMA/cycles/RUN-AUG-DOM/summary` → status DRAFT, closesAt 2099-12-31 EOD IST, 2 lines (PRO2116-TIP, PRO2114-CGO), totals across PW1-PW4/M09/M10, canEdit=true.
3. `GET .../indent-lines` → paged grid: product info parsed from name/attributes, stock 25 (aging split), LivePO 4, pipeline, offtake/retail trends, values 5/4/6/5/null/null for TIP line, editable cells with version numbers.
4. Dealer edits: `PUT .../line-PRO2116-TIP/cells/2026-M09` `{value: 22, expectedVersion: 0}` → new fact created; `PUT .../batch` fixes several cells → 200/207.
5. Optional: `POST .../indent-lines` `{productMemberId: P-FERT-BUS1}` with Idempotency-Key → 201 new line (must be FERT+active+not already ACTIVE).
6. `GET .../submit-preview` → HAS_WARNINGS ("1 lines have no entry. They go up as zero.") if a line blank; recipient = North Cluster (parent of Sharma).
7. `POST .../submit` `{taskId: TK-D-D…, expectedVersion: 0}` + Idempotency-Key → task SUBMITTED; subsequent writes → 409 ERR_TASK_SUBMITTED; repeat submit with same key → replayed result.

**Conflict/edge flows:** past cutoff → 409 ERR_WINDOW_CLOSED; run CLOSED → ERR_CYCLE_CLOSED; version drift → ERR_VERSION_CONFLICT (or per-cell rejected in batch); wrong dealer token → 403 ERR_DEALER_SCOPE; inactive dealer/product → 404/422; duplicate line → 409 ERR_LINE_EXISTS.

---

# Important Files

| File | Why |
|---|---|
| `service/CycleContextService.java` | Cycle/task resolution + writability guards — every request flows through it |
| `service/IndentReadService.java` | Entire read model (LoadedCycle, totals, trends, line assembly, product parsing) |
| `service/IndentCommandService.java` | Cell upsert, batch, add-line with all conflict/validation rules |
| `service/SubmissionService.java` | Preview + submit state machine |
| `service/IdentityService.java` | JWT↔dealer authorization |
| `config/SecurityConfig.java` | JWT decoder, filter chain, 401/403 JSON |
| `api/*Controller.java` + `api/dto/*Dtos.java` | Public HTTP contract |
| `api/error/*` | ApiError/ApiException/GlobalExceptionHandler error envelope |
| `domain/FactPlanning.java`, `WorkflowRun.java`, `WorkflowTask.java`, `PlanningCombination.java`, `DimensionMember.java` | The five entities the API actually touches deeply |
| `src/main/resources/db/schema.sql` | Authoritative DDL (29 tables) |
| `src/main/resources/db/seed-data.sql` | Demo fixtures (RUN-AUG-DOM, dealers, products, measures, tasks) |
| `src/main/resources/application.yml` (+ -dev.yml) | Datasource, JWT secret, sql init, dev profile |
| `pom.xml`, `README.md`, `jwt-token.ps1`, `VECVplan_Dealer_Indent_Postman_Collection.json` | Stack, ops docs, dev token minting, manual API collection |

---

# Key Dependencies

Spring Boot 3.5.16 parent · starter-web · starter-data-jpa (Hibernate) · starter-validation · starter-security · starter-oauth2-resource-server · starter-actuator · postgresql (runtime) · starter-test + spring-security-test (test scope, unused). Java 21, Maven. **Absent:** Flowable/BPMN, messaging, cloud SDKs, Feign/WebClient, cache, Flyway/Liquibase, Lombok, Redis. Idempotency is an in-process map.

---

# Recommended Change Areas

1. **CSM/RSM/VH step endpoints** — reuse CycleContextService with parameterized scope level ("Cluster"…) and measures (`DomCsmIndent`…); the schema/seed already support it.
2. **Notifications on submit** — hook in `SubmissionService.submit` after saveAndFlush.
3. **Durable idempotency** — replace `IdempotencyStore` with a DB table (survives restart, safe multi-instance).
4. **Real IdP** — swap `jwtDecoder` to JWKS/RS256; remove committed secrets.
5. **Fine-grained RBAC** — enforce `role_permission` (action×measure) instead of dealer-scope only.
6. **Audit trail** — write `audit_log` rows on every cell save (tables/seed ready).
7. **Run contribution / consolidation** — implement `run_contribution` rollups into master runs (data exists, no code).
8. **DERIVED measure engine** — materialize OfftakeL3 etc. instead of Java-side trend computation (measure.operation metadata already declares the formulas).
9. **Tests** — build the P0 suite listed in TestCoverage.md; wire test-reset.sql into @SpringBootTest.
10. **DB paging** — move list pagination/sorting into repository queries for scale.
11. **Production hardening** — CORS config for the real frontend, rate limiting, secret rotation, health/readiness probes beyond default.

---

# AI Notes (operational guidance)

- **Vocabulary:** cycle = workflow_run; dealer task = workflow_task (scope "Dealer"); indent cell = fact_planning row (measure DomDealerIndent, run-scoped, dim2_market=dealer); line = ACTIVE planning_combination rendered as `line-<productCode>`; reference facts have workflow_run_id NULL; horizon = time_bucket[] resolved to time_period (weeks roll to parent month).
- **ID shapes differ by direction:** read/write paths address a product by `line-<productCode>`, but `POST /indent-lines` takes the **dimension member id** (`P-FERT-BUS1`). Use `GET /indent-lines/fert-options` to discover valid ids; `search` on `GET /indent-lines` cannot, because it only filters existing lines.
- **Add-line writes eligibility, not values:** it creates/reactivates the `planning_combination` only. No `fact_planning` row is written, so the new line's cells are `null` and it will trigger `LINES_WITHOUT_ENTRY` at submit-preview until the dealer fills it in.
- **IDs you'll see:** dealers D-DLR-SHARMA/KHANNA/PUNE, products P-FERT-TIP/CGO/HD1/BUS1, cycle RUN-AUG-DOM, tasks TK-D-*, periods 2026-M08-PW1..PW4, 2026-M09, 2026-M10.
- **Transactions:** write methods are `@Transactional` and `saveAndFlush`; reads are `readOnly=true`; open-in-view is OFF — never touch lazy state outside transactions (there are no lazy relations anyway).
- **Error codes are the contract:** keep using ApiException factories with the established code names (ERR_VERSION_CONFLICT, ERR_CYCLE_CLOSED, ERR_TASK_*, ERR_WINDOW_CLOSED, ERR_LINE_EXISTS, ERR_NOT_A_FERT, ERR_CELL_LOCKED, ERR_PERIOD_NOT_IN_CYCLE, ERR_DEALER_SCOPE, …) rather than inventing new shapes.
- **Don't add JPA relationship mappings** — the flat string-ID style is intentional; extend LoadedCycle-style service assembly instead.
- **Seed SQL must stay idempotent** (`IF NOT EXISTS` / `ON CONFLICT DO NOTHING`) because it runs on every startup alongside live API-written rows (unique cell constraint protects API data).
- **Time:** all deadline logic uses Asia/Kolkata end-of-day; tests around cutoffs must account for that zone.
- **Batch is partial-success by design** (207 MULTI_STATUS) — clients must read `rejected[]`.
- **No automation exists for expiry** — EXPIRED/CANCELLED task states and run closure come from outside this codebase.
- **DB may contain foreign tables** (`act_*`/`flw_*` Flowable-style) from other systems in the same database — never drop/manage them (see comments in test-reset.sql).
