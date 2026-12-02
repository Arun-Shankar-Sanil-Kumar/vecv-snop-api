# Project Overview — vecv-snop-api

## Purpose

`vecv-snop-api` is a Spring Boot REST backend for **dealer indent planning** inside VE Commercial Vehicles' (VECV) Sales & Operations Planning (S&OP) process. It is the **dealer-facing slice** of a larger S&OP platform: authenticated dealers view their planning cycle, fill in monthly/weekly vehicle quantity "indents" (demand requests) per product, and submit them to their Cluster Sales Manager (CSM) before a cutoff deadline.

The project was generated from a reference database script (`docs/seed2.sql`), which defines a generic multi-dimensional planning schema (dimensions, measures, workflow runs, facts). The backend exposes a narrow, role-scoped API over that schema for the **Domestic Dealer Flow** workflow.

## Business Domain

**Automotive S&OP — Dealer Demand Collection (Domestic flow).**

- VECV sells commercial vehicles (tippers, cargo trucks, buses) through a hierarchy: **Region → Cluster (CSM) → Dealer**.
- Every monthly S&OP cycle, each dealer receives a *cycle* (workflow run) with a *task* scoped to their dealer ID, a time horizon (e.g. 4 planning weeks + 2 months), and a set of eligible products (planning combinations).
- The dealer enters a **DomDealerIndent** quantity per product per period ("cell"), guided by reference data (stock aging, live purchase orders, pipeline, offtake/retail trends, previous cycle values).
- When the cycle window closes, the dealer submits the whole indent; it then rolls up through CSM/RSM/VH steps (downstream steps are out of scope of this API).

## Main Capabilities

1. **Identity** — return the authenticated user's profile and dealer binding from the JWT.
2. **Cycle summary** — dealer's cycle header: status, closing time, line count, monthly totals, blank-line warnings, permissions.
3. **Indent line listing** — paged, searchable grid of product lines with editable cells plus reference columns (stock breakdown, live PO, pipeline, offtake/retail trends, previous cycle).
4. **Indent editing** — add a product line; save a single cell or a batch of cells with optimistic-locking versions and per-cell rejection reporting.
5. **FERT discovery** — list the active FERT catalog annotated with whether this dealer can still add each one (`GET .../indent-lines/fert-options`); the only endpoint that can populate an "Add FERT" picker.
6. **Submission** — pre-submit validation preview (warnings, readiness) and final submission of the dealer task, with idempotency keys.

## High-Level Architecture

Classic three-layer Spring Boot monolith:

```
HTTP Client (frontend/Postman)
        │  Bearer JWT (HS256)
        ▼
api/        Controllers (5) + DTO records + GlobalExceptionHandler
        │
        ▼
service/    Business logic (Identity, CycleContext, IndentRead, IndentCommand, Submission, Token, Idempotency)
        │
        ▼
repository/ Spring Data JPA repositories (25 interfaces, derived queries, no custom SQL)
        │
        ▼
domain/     25 JPA entities mapped 1:1 to PostgreSQL tables
        │
        ▼
PostgreSQL  (29 tables: schema.sql + seed-data.sql + workbook-data.sql + auth-seed.sql on startup)
```

Key architectural traits:
- **No ORM relationships** — entities reference each other by string IDs only; joins are done in service code. This keeps the multi-dimensional model flexible.
- **Fact-table storage** — all planning numbers live in one table `fact_planning`, keyed by (run, scenario, measure, period, product, market). "Cells" are fact rows.
- **Reference vs run-scoped facts** — reference data (stock, pipeline, offtake) has `workflow_run_id = NULL`; editable indents have `workflow_run_id = <cycle id>`.
- **Stateless security** — JWT resource server; every mutating call re-authorizes dealer scope from the token's `dealer_member_id` claim.
- **Optimistic concurrency** — `fact_planning` and `workflow_task` carry JPA `@Version` columns; clients send `expectedVersion`.
- **In-memory idempotency** — `IdempotencyStore` (ConcurrentHashMap) replays stored results for retried POSTs (add-line, submit). Not durable across restarts.
- **No external integrations** — pure DB-backed service; reference data is assumed pre-loaded by ETL.

## Frameworks & Runtime

- Java 21, Spring Boot 3.5.16 (parent POM)
- Spring Web, Spring Data JPA (Hibernate), Bean Validation, Spring Security OAuth2 Resource Server, Actuator
- PostgreSQL driver (runtime)
- Maven build; packaged via spring-boot-maven-plugin
- Port 8080; JPA `open-in-view: false`; `ddl-auto: none` (schema managed by `db/schema.sql`, not Hibernate)

## Data Model Snapshot

29 tables. The core triad used by the API:
- `workflow_run` (cycle) + `workflow_task` (dealer's assignment, status/cutoff/version)
- `time_bucket` + `time_period` (horizon: ordered editable periods)
- `fact_planning` (measure values: editable indent cells + reference facts)
- `planning_combination` (which products a dealer may plan)
- `dimension_member` (dealers, products, clusters, regions as a self-referencing hierarchy)

## Runtime Flow (single request)

1. JWT validated (HS256, shared secret); roles → `ROLE_*` authorities; `dealer_member_id` extracted.
2. Controller calls `IdentityService.authorize(jwt, dealerId)` — token dealer must match path `dealerId` (admins without dealer claim pass).
3. `CycleContextService.resolve(dealerId, cycleId)` loads dealer, run, task, buckets/periods, computes `closesAt` (cutoff end-of-day Asia/Kolkata) and `writable`.
4. Service performs its logic (read assembly or guarded write) inside a transaction; writes use `saveAndFlush`.
5. DTOs are returned; errors map to a uniform `ApiError` JSON envelope with `X-Request-Id`.

## Configuration Profiles

- **default** — seeds schema + data; shipped tasks are OPEN with cutoff 2099-12-31 (writes work).
- **dev** (`--spring.profiles.active=dev`) — additionally runs `dev-reopen-task.sql` to reopen tasks for local write testing.

## Notes for AI

- Terminology mapping: **cycle = workflow_run**, **dealer task = workflow_task**, **indent cell = fact_planning row** with measure `DomDealerIndent`, **line = planning_combination** rendered as `line-<productCode>`.
- The POST add-line body takes the **dimension member id** (`P-FERT-BUS1`), not the product code (`STARBUS-U`) — the reverse of `lineId`. Use `GET .../indent-lines/fert-options` to discover valid ids.
- No BPMN engine, no message queues, no cloud SDKs, no Flyway/Liquibase (plain SQL init), and currently **no tests in the repo** (README references a test that is not present).
