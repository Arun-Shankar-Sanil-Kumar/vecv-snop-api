# Repositories — vecv-snop-api

Package: `com.vecv.snop.repository`. All 25 are Spring Data `JpaRepository` interfaces with **derived query methods only** — there is no `@Query`, no native SQL, no custom implementations, no specifications/criteria builders.

Entities reference each other by plain string IDs (no JPA `@ManyToOne`/`@OneToMany`), so there are no relationship fetch semantics to manage; all assembly happens in services.

## Active repositories (used by services)

### FactPlanningRepository — `JpaRepository<FactPlanning, String>`
The workhorse table (all planning values).

| Method | Purpose |
|---|---|
| `findByWorkflowRunIdAndMeasureId(runId, measureId)` | Load all cells of a measure for a cycle (e.g. all `DomDealerIndent` for RUN-AUG-DOM) |
| `findByWorkflowRunIdIsNullAndMeasureIdInAndDim2Market(Collection<String> measureIds, String dim2Market)` | Reference facts (run-independent) for a dealer across many measures |
| `findByWorkflowRunIdIsNullAndMeasureIdAndDim1ProductAndDim2Market(measureId, product, market)` | Single reference fact (currently unused by services) |
| `findByWorkflowRunIdAndMeasureIdAndPeriodIdAndDim1Product(...)` | Cell lookup without market (unused) |
| `findByWorkflowRunIdAndMeasureIdAndPeriodIdAndDim1ProductAndDim2Market(...)` | Single-cell upsert lookup in `saveCell` |

Key indexes supporting these: `idx_fact_planning_run_measure`, `idx_fact_planning_ref`, `idx_fact_planning_period`; uniqueness via `uq_fact_planning_cell`.

### DimensionMemberRepository — `JpaRepository<DimensionMember, String>`
| Method | Purpose |
|---|---|
| `findById` (inherited) | Dealer / product / parent org resolution |
| `findByCodeAndLevel(code, level)` | Resolve `lineId` → FERT product |
| `findByCode(code)` | (unused by services) |
| `findByParent(parent)` | (unused) children of an org node |
| `findByDimensionAndLevel(dimension, level)` | FERT catalog for `GET .../indent-lines/fert-options` (`"PRODUCT"`, `"LVL-FERT"`) |

### WorkflowTaskRepository — `JpaRepository<WorkflowTask, String>`
| Method | Purpose |
|---|---|
| `findByWorkflowRunIdAndScopeDim1MemberAndTaskScopeLevel(runId, member, scopeLevel)` | **The** dealer-task lookup used by `CycleContextService.resolve` (scope level constant `"Dealer"`); supported by `idx_workflow_task_run_scope` |

### WorkflowRunRepository — `JpaRepository<WorkflowRun, String>`
| Method | Purpose |
|---|---|
| `findByWorkflowId(workflowId)` | All runs of a workflow — used to find the *previous* run (max base period < current) for "was/last cycle" columns |

### TimeBucketRepository — `JpaRepository<TimeBucket, String>`
| Method | Purpose |
|---|---|
| `findByWorkflowRunIdOrderBySequenceAsc(runId)` | Ordered horizon buckets for a cycle (also used for previous-run alignment) |

### TimePeriodRepository — `JpaRepository<TimePeriod, String>`
| Method | Purpose |
|---|---|
| `findById` (inherited) | Period label / grain / parent resolution |
| `findByParentPeriodId(parentId)` | (unused) week→month children |

### PlanningCombinationRepository — `JpaRepository<PlanningCombination, String>`
| Method | Purpose |
|---|---|
| `findByDim2Member(dealerId)` | All product lines for a dealer (filtered ACTIVE in service); also tenant inheritance in `addLine` |

### MeasureRepository — `JpaRepository<Measure, String>`
| Method | Purpose |
|---|---|
| `findByMeasureType(measureType)` | (unused by current services) |

### AppUserRepository — `JpaRepository<AppUser, String>`
| Method | Purpose |
|---|---|
| `findByUserId(userId)` | Login lookup in `TokenService` (username = user_id) |

### UserRoleRepository — `JpaRepository<UserRole, String>`
| Method | Purpose |
|---|---|
| `findByAppUser(appUserId)` | Role ids (`R-DLR` …) for a user during login |

### RoleRepository — `JpaRepository<Role, String>`
| Method | Purpose |
|---|---|
| `findByRoleId(roleId)` | Resolve role id → role **code** (`DEALER`, `ADMIN`, …) for the JWT `roles` claim |

## Pure CRUD repositories (no custom methods; mapped tables exist for completeness / future phases)

| Repository | Entity | Table |
|---|---|---|
| `TenantRepository` | Tenant | tenant |
| `DimensionRepository` | Dimension | dimension |
| `DimensionLevelRepository` | DimensionLevel | dimension_level |
| `MeasureDimensionRepository` | MeasureDimension | measure_dimension (composite PK) |
| `MeasureOperatorRepository` | MeasureOperator | measure_operator |
| `ScenarioRepository` | Scenario | scenario |
| `PlanningHorizonRepository` | PlanningHorizon | planning_horizon |
| `HorizonBucketRepository` | HorizonBucket | horizon_bucket (composite PK) |
| `CycleTypeRepository` | CycleType | cycle_type |
| `CycleFlowRepository` | CycleFlow | cycle_flow |
| `WorkflowRepository` | Workflow | workflow |
| `WorkflowVersionRepository` | WorkflowVersion | workflow_version |
| `WorkflowStepRepository` | WorkflowStep | workflow_step |
| `RunContributionRepository` | RunContribution | run_contribution |

Note: tables `tenant_dimension_slot`, `reason_code`, `role_permission`, `audit_log` have **no entities or repositories** — they exist only as SQL seed/workbook data (governance/audit model reserved for later phases). `app_user`, `role`, and `user_role` now have entities/repos used exclusively by the login path (`TokenService`).

## Patterns & cautions for AI

- **No pagination at DB level** — list endpoints load everything then page in memory (`IndentReadService.list`).
- **N+1 product lookups** — mitigated only by `LoadedCycle.productCache`; new code should reuse it. `fertOptions` does not use `LoadedCycle` (it has no per-cycle data), so it does one parent lookup per product via `toProductReference` — acceptable for a catalog-sized list.
- **No locks** — concurrency relies solely on `@Version` optimistic locking; concurrent batch saves of the same cell will throw `ObjectOptimisticLockingFailureException` → mapped to 409.
- Adding joins/mappings (e.g. `@ManyToOne`) would be a **departure** from the current flat-ID style; keep consistency.
