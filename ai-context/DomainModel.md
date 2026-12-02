# Domain Model — vecv-snop-api

Package: `com.vecv.snop.domain` (+ `domain.enums`). 25 JPA entities + 5 enums. All entities: no-arg constructor, getters/setters, **no JPA relationship annotations** — cross-entity references are string IDs. Two entities use `@Version` (`FactPlanning`, `WorkflowTask`; `WorkflowRun` also has `@Version`). Two use composite `@IdClass` (`HorizonBucket`, `MeasureDimension`).

---

## Multi-dimensional planning core

### Tenant
Table `tenant`. Multi-tenancy placeholder. Fields: `tenantId` (PK), `code`, `name`, `status`, `settings` (free text, e.g. fiscal year start). Used by seed only; API assumes tenant "VECV".

### Dimension
Table `dimension`. Planning dimension definitions: `dimensionId` (PK), `tenant`, `code` (`MARKET_DOMESTIC`, `MARKET_COCO`, `MARKET_IB`, `MARKET_IS`, `PRODUCT`), `name`, `description`.

### DimensionLevel
Table `dimension_level`. Hierarchy levels within a dimension: `levelId` (PK), `dimension` (code string), `levelNo`, `code` (e.g. `LVL-FERT`, `LVL-DOM-DEAL`), `name`.

### DimensionMember
Table `dimension_member`. **The universal member table** — dealers, products, clusters, regions, countries, outlets all live here. Fields: `memberId` (PK, e.g. `D-DLR-SHARMA`, `P-FERT-TIP`), `sourceSystem` (SAP), `sourceCode` (SAP material/dealer code), `code`, `dimension`, `level`, `parent` (member ID of parent — self hierarchy), `name`, `isActive`, `attributes` (free text used by product parsing: "tonnage 16.2; BS VI; Diesel").
- **Relationships (logical):** Region → Cluster → Dealer; Vertical → FERT product; VH → RBH → COCO CSM → Outlet; Global → Region → Country.
- **Used by:** IdentityService (dealer profile), CycleContextService (dealer lookup), IndentReadService (product refs, recipient), IndentCommandService (product validation), LoadedCycle (product cache).

### Measure
Table `measure`. Catalog of all measurable quantities: `measureId` (PK, e.g. `DomDealerIndent`, `Offtake`), `displayLabel`, `shortLabel`, `unit`, `measureType` (`STORED`|`DERIVED`), `source` (provenance text: "ECC…", "OLAP stock feed…"), `operation` (DERIVED only: `ROLLING_SUM`, `SHIFT`, `ADD`, `SUBTRACT`, `FROM_RUN`), `inputs` (JSON array text), `params` (JSON text), `defaultAggregation`, `timeAggregation`, `runScope` (`RUN_SCOPED`|`INDEPENDENT`). Currently metadata-only — derived measures are *not* computed by the API (trends are computed in Java instead).

### MeasureDimension
Table `measure_dimension` (composite PK `measureId`+`slotNo`). Declares which dimension occupies which slot for a measure: `dimension`, `baseLevelId`. Slot convention: 1=PRODUCT, 2=flow's MARKET, 3=free.

### MeasureOperator
Table `measure_operator`. Operator catalog for derived measures: `operatorCode` (PK), `inputCount`, `expectedParams`, `category`, `description`.

### Scenario
Table `scenario`. Planning scenario: `scenarioId` (PK, e.g. `SC-BASE`), `code`, `name`, `scenarioType` (`baseline`|`whatif`|`frozen`), `isLocked`. Facts carry `scenarioId`; API only uses the run's scenario (no what-if UI yet).

### TimePeriod
Table `time_period`. Calendar: `periodId` (PK, `2026-M08` or `2026-M08-PW1`), `grain` (**enum Grain**: `YEAR|QUARTER|MONTH|PLANNING_WEEK`), `label`, `startDate`, `endDate`, `parentPeriodId` (week→month), `sequenceInParent` (week no. 1-4), `calendarYear/Month`, `fiscalYear`, `fiscalQuarter`, `fiscalMonthNo`. **Used for:** labels, week→month rollups, parent month id.

### PlanningHorizon / HorizonBucket
`planning_horizon`: `planningHorizonId` (PK, `PH-ROLL`), `code`, `name`, `description`.
`horizon_bucket` (composite PK `planningHorizonId`+`seq`): template offsets defining a horizon shape — `offsetType` (`CURRENT_MONTH`|`MONTH_OFFSET`), `offsetN`, `grain`, `note`. E.g. PH-ROLL = 4 planning weeks of current month + 2 monthly buckets. (Template data; concrete instances are `time_bucket` rows on a run.)

### PlanningCombination
Table `planning_combination`. **Eligible (product × market-member) pairs** — the source of "lines" in the grid. Fields: `comboId` (PK, `PC-01` or `C-<uuid>`), `tenant`, `dim1Member` (product), `dim2Dimension` (market dimension code), `dim2Member` (dealer/outlet/country…), `status` (**enum CombinationStatus**: `ACTIVE|PROPOSED|RETIRED`), `note`. Unique on (tenant, dim1, dim2dim, dim2member). Dealer-added lines create/re-activate rows here.

---

## Workflow (custom, table-driven — no BPMN engine)

### CycleType
Table `cycle_type`. Cycle template: `cycleTypeId` (PK, `CT-MONTHLY`|`CT-RUSH`), `code`, `name`, `cadence`, `defaultPlanningHorizonId`, `defaultScenarioId`, `consolidationGrain`, `consolidatedMeasureId`, `basePeriodOffset`.

### CycleFlow
Table `cycle_flow`. Links a cycle type to a child workflow: `cycleFlowId` (PK), `cycleTypeId`, `childWorkflowId`, `planningHorizonId`, `sourceMeasureId` (measure contributed upward), `contributionMode` (`ADD`|`REALLOCATE`), `sequence`, `active`.

### Workflow
Table `workflow`. Flow definition: `workflowId` (PK, `WF-DOMESTIC`…), `code`, `name`.

### WorkflowVersion
Table `workflow_version`. Versioned workflow config: `workflowVersionId` (PK), `workflowId`, `versionNo`, `status`, `effectiveFrom/To`, `isFrozen`.

### WorkflowStep
Table `workflow_step`. Steps within a flow: `stepId` (PK, `DS-1` dealer step…), `workflowId`, `stepNo`, `role` (`Dealer|CSM|RSM|VH|…`), `writesMeasure`, `taskScopeDimension/Level`, `entryDimension/Level`, `editDownToLevel`, `drillDimension/Level`, `referenceMeasures` (CSV text), `cutoffOffsetDays`, `workflowVersionId`. **Metadata for the whole ladder** — the dealer API hardcodes step DS-1 semantics rather than reading this table.

### WorkflowRun
Table `workflow_run`. **A "cycle" instance in API terms.** Fields: `workflowRunId` (PK, `RUN-AUG-DOM`), `cycleTypeId`, `cycleFlowId`, `workflowId`, `parentRunId` (master/child linkage), `flow` (**enum RunFlow**: `MASTER|DOMESTIC|COCO|IB|IS|RUSH`), `basePeriodId`, `planningHorizonId`, `scenarioId`, `status` (**enum RunStatus**: `OPEN|CLOSED`), `startedBy`, `startedAt`, `completedAt`, `workflowVersionId`, `@Version version`.

### WorkflowTask
Table `workflow_task`. **A person's assignment in a run** — the unit of submit/lock. Fields: `taskId` (PK, `TK-D-SHARMA`), `workflowRunId`, `stepId`, `taskScopeLevel` (`Dealer|Cluster|COCO CSM|…`), `scopeDim1Member` (dealer/cluster id — the scoping member), `scopeDim2Member`, `owner` (app user id), `status` (**enum TaskStatus**: `OPEN|SUBMITTED|EXPIRED|IN_PROGRESS|CANCELLED`), `cutoffDate`, `submittedAt`, `@Version version`. Lookup key used by API: (run, scopeDim1Member, taskScopeLevel="Dealer").

### RunContribution
Table `run_contribution`. Roll-up of child runs into master: `contributionId` (PK), `sourceRunId`, `targetRunId`, `sourceMeasureId`, `contributionMode`, `contributionFactor` (text e.g. "+1"), `effectivePeriodId`, `status`, create/approve/cancel audit fields. Seed only; no service usage yet.

---

## Fact storage

### FactPlanning
Table `fact_planning`. **The single fact table for all measure values** (editable indents + reference history). Fields:
- `factId` (PK) — seed uses `F-xxxx`; API-created rows use deterministic `cycleId::measure::productId::periodId`.
- `workflowRunId` — **NULL = reference/independent fact**; set = run-scoped (editable) value.
- `scenarioId`, `measureId`, `periodId`, `dim1Product`, `dim2Market` (dealer/outlet/…; may be NULL for product-only facts like VH-level).
- `value` (Integer), `@Version version` (NOT NULL default 0), `updatedAt` (set by `@PrePersist`/`@PreUpdate`).
- Unique constraint `uq_fact_planning_cell` on (run, scenario, measure, period, product, market) — safe seeding alongside API writes.

**API conventions:** editable cell = measure `DomDealerIndent` + run + dealer market; reference rows for the grid have `workflow_run_id IS NULL`.

---

## Governance / login (used only by TokenService)

### AppUser
Table `app_user`. Login identity: `userId` (PK, e.g. `U-D-GG` — the `username` posted to `/login`), `tenant`, `externalIdSso`, `name`, `anchorMemberScope` (free text like `D-DLR-SHARMA (Sharma Motors)` — parsed for the dealer claim), `isActive`, `passwordHash` (BCrypt).

### UserRole
Table `user_role`. Assignment row: `userRoleId` (PK), `tenant`, `appUser` (user id), `role` (role **id** like `R-DLR`).

### Role
Table `role`. Catalog: `roleId` (PK), `tenant`, `code` (`DEALER`, `CSM`, `ADMIN`, … — what goes into the JWT `roles` claim), `name`, `description`.

**Login chain:** `AppUserRepository.findByUserId` → BCrypt check → `UserRoleRepository.findByAppUser` → `RoleRepository.findByRoleId` → role codes; dealer claim from `anchorMemberScope` only when the parsed member is a `DimensionMember` at `LVL-DOM-DEAL`.

---

## Enums

| Enum | Values | Column |
|---|---|---|
| `CombinationStatus` | ACTIVE, PROPOSED, RETIRED | planning_combination.status |
| `Grain` | YEAR, QUARTER, MONTH, PLANNING_WEEK | time_period.grain |
| `RunFlow` | MASTER, DOMESTIC, COCO, IB, IS, RUSH | workflow_run.flow |
| `RunStatus` | OPEN, CLOSED | workflow_run.status |
| `TaskStatus` | OPEN, SUBMITTED, EXPIRED, IN_PROGRESS, CANCELLED | workflow_task.status |

---

## Conceptual ER (string-ID style)

```
tenant ──< dimension ──< dimension_level
                    └──< dimension_member (self parent)
scenario                     planning_horizon ──< horizon_bucket
measure ──< measure_dimension     │
measure_operator                  │ template
                                  ▼
cycle_type ──< cycle_flow ──> workflow ──< workflow_version ──< workflow_step
     │                              │
     └──> workflow_run <────────────┘  (flow, base period, scenario, status)
              ├──< time_bucket ──> time_period (week→month parent)
              ├──< workflow_task (scope member, status, cutoff, version)
              ├──< run_contribution (child→master)
              └──< fact_planning (run-scoped cells; reference facts have run=NULL)
                        ▲
planning_combination (product × market eligibility = "lines") ─┘ (by member ids)
```
