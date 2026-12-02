# "BPMN" / Workflow Processes — vecv-snop-api

## Important: no BPMN engine

This project contains **no BPMN files** (`src/main/resources/bpmn` does not exist) and **no Flowable/Camunda/ Camunda-like dependencies**. Workflow is implemented as a **custom, table-driven state machine** (`workflow`, `workflow_version`, `workflow_step`, `workflow_run`, `workflow_task`, `cycle_flow`, `cycle_type`, `run_contribution`) with transitions performed imperatively in Java services.

The DB (`test-reset.sql` comments) notes that the shared database also hosts unrelated `act_*`/`flw_*` Flowable-style engine tables from other systems — **this API neither reads nor writes them**.

What follows documents the *business process* encoded in the tables + the code paths that drive the dealer step of it.

---

## Conceptual process: Monthly S&OP (CT-MONTHLY)

### Configuration (seed)

- **Cycle type** `CT-MONTHLY` (Monthly S&OP), horizon PH-ROLL, scenario SC-BASE, consolidation measure `IsoConsolidatedIndent`.
- **Master run** (flow MASTER) spawns **child flow runs** via `cycle_flow` (sequence 1 each, contribution ADD):
  1. CF-01 → WF-DOMESTIC (Domestic Dealer Flow, horizon PH-ROLL, contributes `DomVerticalIndent`)
  2. CF-02 → WF-COCO (PH-3MONTH, `CocoVerticalIndent`)
  3. CF-03 → WF-IB (PH-MONTHLY, `IbGlobalIndent`)
  4. CF-04 → WF-IS (PH-MONTHLY, `IsCustomerDemand`)

### Domestic flow ladder (WF-DOMESTIC, workflow_version WV-DOM-001)

```
                        RUN-AUG-MASTER (MASTER, OPEN)
                                 │ cycle_flow (ADD)
     ┌──────────────┬────────────┴─────────┬──────────────┐
 RUN-AUG-DOM      RUN-AUG-COCO          RUN-AUG-IB     RUN-AUG-IS
 (DOMESTIC)        (COCO)                (IB)           (IS)
     │
     ▼ per step → workflow_task instances
```

| Step | Role | Writes measure | Task scope | Cutoff offset (days) |
|---|---|---|---|---|
| DS-1 | **Dealer** | DomDealerIndent | MARKET_DOMESTIC / LVL-DOM-DEAL | 15 |
| DS-2 | CSM | DomCsmIndent | LVL-DOM-CSM (drills to DEALER) | 18 |
| DS-3 | RSM | DomRsmIndent | LVL-DOM-RSM | 20 |
| DS-4 | VH | DomVerticalIndent | PRODUCT / LVL-VERT | 22 |

Analogous ladders exist for COCO (CS-1→CS-3: Outlet→RBH→COCO VH), IB (IS-1→IS-3: Country→Region→Global), IS (ISS-1), Rush (RS-1→RS-3: RSM→VH→ISO).

### Dealer-step business flow (implemented by this API)

```
Cycle opened (Central Planning seeds workflow_run OPEN + workflow_task per dealer)
        │
        ▼
Dealer authenticates (JWT bound to dealer_member_id)
        │
        ▼
GET /summary  ──►  resolve(run OPEN, task OPEN, window open)  ──► status DRAFT
        │
        ▼
GET /indent-lines   (grid: combinations + cells + reference data + prev-run "was")
        │
        ├─► GET  /indent-lines/fert-options  (addable FERT catalog for the picker)
        ├─► POST /indent-lines            (add FERT line, idempotent)
        ├─► PUT  .../cells/{period}       (single cell, expectedVersion)
        └─► PUT  .../batch                (multi-cell, per-cell accept/reject, 207)
        │           (all writes: requireWritable + bucket editable + optimistic lock)
        ▼
GET /submit-preview  ──►  READY | HAS_WARNINGS | BLOCKED
        │
        ▼ (READY/HAS_WARNINGS)
POST /submit  (Idempotency-Key; taskId + expectedVersion checks)
        │
        ▼
workflow_task.status := SUBMITTED, submitted_at := today (Asia/Kolkata)
        │
        ▼
(Out of API scope) CSM step DS-2 task TK-CSM-N reviews rolled-up cluster demand;
                   further steps up to VH/ISO; run_contribution rows roll child
                   runs into master; finally workflow_run.status := CLOSED.
```

### State machines

**WorkflowRun.status** (`RunStatus`): `OPEN` → `CLOSED` (no code path in this API closes runs; assumed external/admin).

**WorkflowTask.status** (`TaskStatus`):
```
OPEN ──submit──► SUBMITTED
OPEN/… ──(external expiry/cancel)──► EXPIRED | CANCELLED | IN_PROGRESS
```
Writable window: run OPEN **and** task OPEN **and** now ≤ cutoff end-of-day (Asia/Kolkata). `writable` gates summary permissions, cell editability, batch, add-line and submit (submit re-checks inline).

### Roll-up / contribution (data-only, not code-driven yet)

`run_contribution` rows model rush-approved quantities flowing into master runs (modes ADD / REALLOCATE with factors like "+1"/"-1" and effective periods). No service reads/writes this table today — reserved for consolidation phase.

---

## CycleContextService as the "process engine"

Every endpoint starts with `CycleContextService.resolve(dealerId, cycleId)` which effectively performs the *token* of a process instance lookup:

1. Process instance = `workflow_run` (cycleId).
2. Work item = `workflow_task` scoped (run, member, "Dealer").
3. Deadline = `task.cutoff_date` end-of-day IST.
4. Guard `requireWritable` implements the "is transition allowed" check (four 409 conflict outcomes).

Transitions implemented: **only the dealer submit transition**. There is no delegation, no timers, no parallel gateways, no history service — cutoffs are evaluated on demand against wall-clock time (`Instant.now()`), not by scheduled jobs (EXPIRED status would be set externally).

---

## Mapping table (BPMN-ish terminology → this codebase)

| Generic workflow concept | Realization here |
|---|---|
| Process definition | `workflow` + `workflow_version` + `workflow_step` rows |
| Process instance | `workflow_run` row |
| Participant lane / role | `workflow_step.role` + task owner (`app_user`) |
| User task | `workflow_task` row |
| Deadline / timer | `workflow_task.cutoff_date` (checked at request time) |
| Task completion | `SubmissionService.submit` → status SUBMITTED |
| Sub-process / called element | `cycle_flow.child_workflow_id` + child `workflow_run.parent_run_id` |
| Gateway | none explicit — guards in `requireWritable` / submit checks |
| Variables | implicit in fact values + run fields (no variable store) |
| Audit/history | `audit_log` table (seeded; API does not write it) |

---

## Seed cycle instance: RUN-AUG-DOM (August 2026)

- Buckets: 2026-M08-PW1..PW4 (weeks), 2026-M09, 2026-M10 — all editable, unlocked.
- Dealer tasks: TK-D-SHARMA (Sharma Motors), TK-D-KHANNA, TK-D-PUNE — OPEN, cutoff 2099-12-31 (so writes work).
- Sharma's combinations: `P-FERT-TIP` (PC-01) and `P-FERT-CGO` (PC-02) ACTIVE, `P-FERT-HD1` (PC-11) PROPOSED. So `GET .../indent-lines/fert-options` for Sharma reports TIP/CGO `canAdd:false`, and HD1/BUS1 `canAdd:true` — posting HD1 reactivates PC-11 rather than inserting a new row.
- Pre-filled DomDealerIndent cells exist for all three dealers (see seed); reference facts provide stock/PO/pipeline/trends.
- Cluster task TK-CSM-N (North cluster, step DS-2) and COCO TK-COCO-KAP exist but have no API endpoints yet.

For local write testing use the **dev** profile (reopens tasks, sets far-future cutoffs).
