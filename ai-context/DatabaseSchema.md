# Database Schema — vecv-snop-api

**Engine:** PostgreSQL. **Migration tool:** none — plain SQL applied at startup via `spring.sql.init.mode: always`:
1. `db/schema.sql` — DDL (`CREATE TABLE IF NOT EXISTS` + indexes + idempotent `ALTER TABLE app_user ADD COLUMN IF NOT EXISTS password_hash`, all idempotent)
2. `db/seed-data.sql` — reference/demo data (all `ON CONFLICT DO NOTHING`)
3. `db/workbook-data.sql` — RBAC/audit workbook data
4. `db/auth-seed.sql` — BCrypt `password_hash` backfill for demo login users (`UPDATE ... WHERE password_hash IS NULL`)
5. (`dev` profile only) `db/dev-reopen-task.sql` — reopens all tasks for local writes

`ddl-auto: none` — Hibernate never generates/alters schema. `db/test-reset.sql` (DROP TABLE CASCADE) exists for a test harness but is not wired to any current test.

No Flyway/Liquibase versioning; changes must be made idempotently in schema.sql.

---

## Table inventory (29 tables)

### Governance / identity
| Table | Purpose | Key columns |
|---|---|---|
| `tenant` | Tenants | tenant_id PK, code, name, status, settings (fiscal year, currency) |
| `tenant_dimension_slot` | Dimension slot conventions per tenant | slot_id PK, tenant, slot_no, dimension_default_convention |
| `reason_code` | Reason codes for adjustments | reason_code_id PK, code, label, is_active |
| `app_user` | Application users (SSO-linked; **login source**) | user_id PK, tenant, external_id_sso, name, anchor_member_scope, is_active, **password_hash** (BCrypt, added idempotently) |
| `role` | Roles | role_id PK, tenant, code (DEALER/CSM/RSM/VH/ISO/PPC/ADMIN), name |
| `user_role` | User↔role assignments | user_role_id PK, tenant, app_user, role |
| `role_permission` | Role permissions (action × measure) | perm_id PK, tenant, role, action (ENTER/VIEW/APPROVE/ADMIN), measure |
| `audit_log` | Value-change audit trail | audit_id PK, fact_planning_id, workflow_run_id, workflow_step_id, app_user_id, old/new_value, reason_code_id, note, created_at |

**Note:** `app_user`, `role`, and `user_role` now have JPA entities/repos used only by `POST /login` (`TokenService`); the remaining governance tables stay SQL-only. Runtime *authorization* still does NOT consult these tables (JWT-only); they model the target-state governance model.

### Multi-dimensional model
| Table | PK | Key columns / notes |
|---|---|---|
| `dimension` | dimension_id | tenant, code (MARKET_DOMESTIC/COCO/IB/IS, PRODUCT), name |
| `dimension_level` | level_id | dimension, level_no, code (LVL-FERT, LVL-DOM-DEAL…), name |
| `dimension_member` | member_id | source_system, source_code, code, dimension, level, parent (self-ref), name, is_active, attributes; **idx** (dimension, level), (parent) |
| `measure` | measure_id | display/short label, unit, measure_type (STORED/DERIVED), source, operation, inputs (JSON text), params, default/time aggregation, run_scope (RUN_SCOPED/INDEPENDENT) |
| `measure_dimension` | (measure_id, slot_no) | dimension, base_level_id |
| `measure_operator` | operator_code | input_count, expected_params, category |
| `scenario` | scenario_id | code, name, scenario_type, is_locked |
| `time_period` | period_id (`2026-M08`, `2026-M08-PW1`) | grain, label, start/end_date, parent_period_id, sequence_in_parent, calendar/fiscal attributes; **idx** (parent_period_id) |
| `planning_horizon` | planning_horizon_id | code, name |
| `horizon_bucket` | (planning_horizon_id, seq) | offset_type, offset_n, grain, note |
| `planning_combination` | combo_id | tenant, dim1_member, dim2_dimension, dim2_member, status, note; **UNIQUE** (tenant, dim1_member, dim2_dimension, dim2_member) |

### Workflow model (custom engine)
| Table | PK | Key columns / notes |
|---|---|---|
| `cycle_type` | cycle_type_id | code, name, cadence, default horizon/scenario, consolidation settings, base_period_offset |
| `cycle_flow` | cycle_flow_id | cycle_type_id, child_workflow_id, planning_horizon_id, source_measure_id, contribution_mode, sequence, active |
| `workflow` | workflow_id | code, name |
| `workflow_version` | workflow_version_id | workflow_id, version_no, status, effective_from/to, is_frozen |
| `workflow_step` | step_id (DS-1…) | workflow_id, step_no, role, writes_measure, task scope/entry/drill dims+levels, reference_measures CSV, cutoff_offset_days; **idx** (workflow_id) |
| `workflow_run` | workflow_run_id (`RUN-AUG-DOM`) | cycle_type_id, cycle_flow_id, workflow_id, parent_run_id, flow (MASTER/DOMESTIC/COCO/IB/IS/RUSH), base_period_id, planning_horizon_id, scenario_id, status (OPEN/CLOSED), started_by/at, completed_at, workflow_version_id, **version int**; **idx** (workflow_id), (parent_run_id) |
| `workflow_task` | task_id (`TK-D-SHARMA`) | workflow_run_id, step_id, task_scope_level (Dealer/Cluster/…), scope_dim1_member (dealer id), scope_dim2_member, owner, status (OPEN/SUBMITTED/EXPIRED/IN_PROGRESS/CANCELLED), cutoff_date, submitted_at, **version int**; **idx** (workflow_run_id, scope_dim1_member, task_scope_level) |
| `run_contribution` | contribution_id | source/target_run_id, source_measure_id, contribution_mode/factor, effective_period_id, status, created/approved/cancelled audit fields |
| `time_bucket` | time_bucket_id | workflow_run_id, period_id, sequence, is_editable, is_locked; **idx** (workflow_run_id, sequence) |

### Fact storage
| Table | PK | Key columns / notes |
|---|---|---|
| `fact_planning` | fact_id (`F-0001` or `run::measure::product::period`) | workflow_run_id (**NULL = reference fact**), scenario_id, measure_id, period_id, dim1_product, dim2_market, value INTEGER, version INTEGER NOT NULL DEFAULT 0, updated_at TIMESTAMPTZ; **UNIQUE** (workflow_run_id, scenario_id, measure_id, period_id, dim1_product, dim2_market); **idx** (run,measure), (measure, dim2_market, dim1_product), (period_id) |

---

## Logical relationships (enforced by convention, not FK constraints)

There are **no FOREIGN KEY constraints** — referential integrity is application-level only.

- `dimension_member.parent` → `dimension_member.member_id` (org/product hierarchy)
- `dimension_member.dimension/level` → `dimension.code` / `dimension_level.code`
- `planning_combination.dim1_member` → product member; `dim2_member` → market member
- `workflow_run.cycle_type_id/cycle_flow_id/workflow_id/scenario_id/planning_horizon_id/base_period_id` → respective tables/periods
- `workflow_task.workflow_run_id` + `scope_dim1_member` (dealer) is the API's scoping key
- `time_bucket.workflow_run_id` + `period_id` → `time_period`
- `fact_planning.workflow_run_id` (nullable) + `dim1_product` + `dim2_market` + `period_id` + `measure_id`

---

## Core data flows

**Reference data (read-only for the API):** ETL/seed loads `fact_planning` with `workflow_run_id = NULL` (Offtake, Retail, stock aging, LivePO, pipeline, StatisticalForecast). Grid columns and trends read these.

**Editable indents:** API writes `fact_planning` rows with `workflow_run_id = <run>`, `measure_id = DomDealerIndent`, `dim2_market = dealer`, deterministic fact_id. JPA `@Version` → optimistic locking; DB unique cell constraint as second line of defense.

**Line eligibility:** `planning_combination` ACTIVE rows for the dealer. New lines inserted mid-cycle (dealer-added FERT) — the add-line POST writes **only** this row, never a `fact_planning` row, so a newly added line's cells are absent until the dealer saves one.

**Cycle state:** `workflow_run.status` + `workflow_task(status, cutoff_date, version)` decide writable/submittable. Submit flips task to SUBMITTED (task `version` increments via `@Version`).

**Month rollup:** weekly `time_period` rows carry `parent_period_id` → month; totals sum facts by bucket, weeks merged to parent month.

---

## Seed snapshot (demo Aug-2026 cycle)

- 1 tenant (VECV), 5 dimensions, 12 levels, 28 members (regions/clusters/dealers, COCO, IB, IS, 3 verticals, 4 FERT products)
- 11 planning combinations (incl. 1 PROPOSED)
- 46 measures (13 STORED indent-ish, 8+ reference STORED, ~15 DERIVED trend/net measures, rush measures)
- Scenarios: SC-BASE, SC-BEST, SC-WORST, SC-FROZEN
- Horizons: PH-ROLL (4 weeks + 2 months), PH-3MONTH, PH-MONTHLY, PH-RUSH
- Workflows WF-DOMESTIC/COCO/IB/IS/RUSH with 14 steps (DS-1 = dealer step)
- Runs: RUN-AUG-MASTER (+ children DOM/COCO/IB/IS), 3 RUSH runs, RUN-SEP-MASTER
- Tasks: TK-D-SHARMA, TK-D-KHANNA, TK-D-PUNE (Dealer, step DS-1), TK-CSM-N (Cluster), TK-COCO-KAP — all OPEN, cutoff 2099-12-31
- DomDealerIndent cells for Sharma (TIP+CGO), Khanna (TIP), Pune (HD1) across 6 buckets (PW1-PW4, M09, M10); reference facts for Sharma/Khanna/Pune
- RBAC workbook: users U-D-GG etc., roles R-DLR/CSM/RSM/VH/ISO/PPC/ADM, 15 role_permissions, audit rows
- `auth-seed.sql`: BCrypt `password_hash` for all 17 seeded users (per-user demo passwords, table in README)

---

## Concurrency & integrity summary

- Optimistic locking: `fact_planning.version`, `workflow_task.version`, `workflow_run.version` (JPA `@Version`)
- Unique cell: `uq_fact_planning_cell`
- Unique combination: `uq_planning_combination`
- No pessimistic locks, no DB FKs, no check constraints (non-negative values enforced only by Bean Validation `@Min(0)` at API layer)
