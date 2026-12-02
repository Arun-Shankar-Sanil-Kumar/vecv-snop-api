# Services — vecv-snop-api

Package: `com.vecv.snop.service`. Plain Spring `@Service`/`@Component` classes; transactions via `@Transactional` (read paths are `readOnly=true`). No AOP besides Spring's transaction proxies; no async/scheduling.

---

## CycleContext (record) + CycleContextService

**Purpose:** the central "resolve the (dealer, cycle) execution context" unit used by every business operation.

### CycleContext record
Fields: `dealerId`, `dealer (DimensionMember)`, `run (WorkflowRun)`, `task (WorkflowTask)`, `buckets (List<TimeBucket>)`, `periods (Map periodId→TimePeriod)`, `closesAt (Instant)`, `writable (boolean)`. Helpers: `cycleId()` = run id, `scenarioId()`.

### CycleContextService
Constants: `BUSINESS_ZONE = Asia/Kolkata`, `DEALER_TASK_SCOPE = "Dealer"`.

- **`resolve(dealerId, cycleId)`**
  1. Load dealer → 404 `ERR_DEALER_NOT_FOUND`; inactive → 404 `ERR_DEALER_INACTIVE`.
  2. Load run (cycle) → 404 `ERR_CYCLE_NOT_FOUND`.
  3. Load task `findByWorkflowRunIdAndScopeDim1MemberAndTaskScopeLevel(cycle, dealer, "Dealer")` → 404 `ERR_TASK_NOT_FOUND`.
  4. Load time buckets ordered by sequence, resolve each to a TimePeriod.
  5. `closesAt` = end-of-day (23:59:59.999999999 Asia/Kolkata) of `task.cutoff_date` (null cutoff → now + 1h).
  6. `writable` = run OPEN && task OPEN && now ≤ closesAt.
- **`requireWritable(context)`** — throws 409 conflicts: `ERR_CYCLE_CLOSED`, `ERR_TASK_SUBMITTED`, `ERR_TASK_LOCKED`, `ERR_WINDOW_CLOSED` (in that precedence). Called before all mutations.
- **`endOfDay(LocalDate)`** static helper.

**Business rule:** editability is *both* cycle-level and task-level AND time-window; per-period editability additionally requires the `time_bucket.is_editable=true && is_locked=false`.

---

## IdentityService

**Purpose:** JWT ↔ dealer identity mapping and authorization.

- **`currentUser(jwt)`** — reads claims: `sub`, `name`, `dealer_member_id` (`CLAIM_DEALER`), `roles`; enriches dealer code/name from `dimension_member` (prefers `source_code` over `code`).
- **`authorize(jwt, dealerId)`** — pass when token's dealer claim equals path dealerId; OR when claim is null AND roles contain `SNOP_ADMIN`/`ADMIN`; else 403 `ERR_DEALER_SCOPE`.
- **`dealerIdOf(jwt)`** — claim accessor (unused by current controllers).
- Claim parsing treats blank or literal `"null"` strings as absent.

**Business rule:** a dealer token can only touch its own dealer's data; admins (no dealer claim) can act on any dealer.

---

## TokenService (login / token issuance)

**Purpose:** validate credentials and mint the 10-minute HS256 bearer token (`POST /login`).

Constants: `DEALER_LEVEL = "LVL-DOM-DEAL"`, `DEFAULT_ROLE = "DEALER"`. Injected: `AppUserRepository`, `UserRoleRepository`, `RoleRepository`, `DimensionMemberRepository`, `PasswordEncoder` (BCrypt bean from `SecurityConfig`), `app.auth.jwt-secret`, `app.auth.token-ttl-minutes` (default 10, must be > 0).

- **`login(LoginRequest)`** (readOnly tx):
  1. `AppUser` by `findByUserId(username)`; unified failure (unknown user, inactive, null `password_hash`, BCrypt mismatch) → 401 `ERR_INVALID_CREDENTIALS` via `ApiException.unauthorized`.
  2. Roles: `user_role` rows for the user → role **codes** via `role` table (`R-DLR` → `DEALER`); empty → `["DEALER"]`.
  3. Dealer claim: parse `anchor_member_scope` (text before `" ("`); include `dealer_member_id` only when the parsed member exists at level `LVL-DOM-DEAL` (`DimensionMemberRepository.findById`) — keeps admin/CSM tokens claim-less.
  4. Sign with Nimbus `SignedJWT` + `MACSigner` using the shared `config/JwtSecretKey` decode (same bytes as `SecurityConfig.jwtDecoder`); claims `sub`, `name`, `roles`, optional `dealer_member_id`, `iat`, `exp = iat + ttl`.
- Returns `LoginResponse { token, tokenType: "Bearer", expiresAt, userId, name, roles }`.

**Business rules:** the TTL is backend-only (never read from the request); failed logins are indistinguishable (no user enumeration).

---

## IndentReadService (largest service, ~660 lines)

**Purpose:** assemble the dealer's indent grid + summary from combinations, facts, reference facts and previous-run facts. Also hosts line/product formatting helpers reused by the command path.

Constants: `MEASURE_DEALER_INDENT = "DomDealerIndent"`, `FERT_LEVEL = "LVL-FERT"`; reference measures: `FinishedGoodsOnHand`, `StockAgingLt60/60to90/90to180/Gt180`, `LivePO`, `PipelineConfirmed`, `FinanceAwaited`, `FinanceCleared`, `HotInquiry`, `Offtake`, `Retail`.

### LoadedCycle (inner class — the read model cache)
Built once per request by `load(context)`:
- `lines` = ACTIVE `PlanningCombination`s for the dealer (`findByDim2Member`, filter status ACTIVE).
- `cells` = map product→period→value for run-scoped `DomDealerIndent` facts of this dealer (skips other markets defensively).
- `cellFacts` = product|period → FactPlanning (for versions).
- `reference` = measure→product→period→value from facts with `workflow_run_id IS NULL` and measure IN reference list and dim2=dealer.
- `previousRun` = same workflow, base period strictly less than current, max base period (used for "was" values and last-cycle totals).
- `previousCells` + `previousPeriodBySequence` from the previous run's buckets (align by bucket sequence).
- `productCache` — lazy DimensionMember per product (N+1 mitigated).

Accessor highlights: `cell`, `cellVersion`, `fact`, `lineVersion` (max version of the product's cells), `hasEntries`, `referenceValue`, `stockBreakdown` (sums aging buckets + total), `trend(measure, product)` → L3/L6/L12 (rolling sums over periods sorted desc by periodId) and LYSM (13th value index 12), `previousRunTotal`, `wasValue(product, sequence)`.

### Public methods
- **`summary(dealerId, cycleId)`** → `DealerCycleSummary`: blankLines = lines with no cells; totals via `totals()`; permissions all = writable; version null→0.
- **`fertOptions(dealerId, cycleId, search)`** (readOnly) → `FertOptions`: every **active** FERT member from `findByDimensionAndLevel("PRODUCT", "LVL-FERT")`, filtered by `search`, sorted by `fertCode` asc. Per item `canAdd` = the dealer has **no ACTIVE** `planning_combination` for it (PROPOSED/RETIRED still count as addable, since `addLine` reactivates them). Top-level `canAddFert` = `context.writable()`. This is the only way to discover addable products — `search` on `list()` filters existing lines only.
- **`list(...)`** → search filter (code/name/memberId contains), assemble lines, sort by comparator on `lineId|fertCode|description|stock|lastCycle` ± desc, in-memory paging.
- **`load(context)` / `loadFor(context)`** — build LoadedCycle (public for command reuse).
- **`totals(loaded)`** → per-month sums: weekly periods roll up to parent month (`parent_period_id`), label gets "(W1-W4)" suffix; blankLines count.
- **`recipient(context)`** → parent org name (cluster) if present, else dealer name (shown on submit screens).
- **`line(combination, loaded, includeReference, includePipeline)`** → assembles IndentLine; cell label = "W"+seqInParent for weeks else period label; cell editable = context.writable && bucket editable && !locked; wasValue from previous run aligned by sequence.
- **`resolveProductFromLineId(lineId)`** — strips "line-" prefix, finds by code+level FERT, falls back to member id → 404 `ERR_LINE_NOT_FOUND`.
- **`lineIdFor(product)`** = "line-" + product code.
- **`toProductReference(member)`** — parses `attributes` text: tonnage regex `tonnage\s+([0-9.]+)` → "16.2T"; fuel keywords CNG/Diesel/Petrol/Electric; application from name (Tipper/Cargo/Bus); AC type from attributes; model = first word + leading number of second word; subVertical = parent member name.

### Private helpers
`cycleLabel` ("S&OP · " + base period label), `statusOf`, `bucketValue`, `monthLabel`, `previousRun` (max base period < current within same workflowId), `previousMonth("YYYY-MMxx")` arithmetic for opening stock, `matches` (search), `comparator` (sort).

**Business rules:**
- Only ACTIVE combinations render as lines.
- Reference columns come from run-independent facts (`workflow_run_id IS NULL`).
- Trends compute L3/L6/L12 as rolling sums of the most recent periods (periodId descending), LYSM = value at index 12 (same month last year proxy).
- Editable flag of a cell = task/cycle writable AND bucket flags.

---

## IndentCommandService

**Purpose:** guarded mutations of indent cells and lines.

- **`saveCell(dealerId, cycleId, lineId, periodId, CellSaveRequest)`** — resolve context, requireWritable, resolve product from lineId, requireEditablePeriod (period must be in cycle: 422 `ERR_PERIOD_NOT_IN_CYCLE`; editable & unlocked: 409 `ERR_CELL_LOCKED`).
  - If no fact: expectedVersion must be 0 (else 409 `ERR_VERSION_CONFLICT`); create new `FactPlanning` with deterministic `factId = cycleId::DomDealerIndent::productId::periodId`, set workflowRunId=cycle, dim2Market=dealer, scenario from run.
  - If exists: `expectedVersion` must equal fact version (else 409); set new value.
  - `saveAndFlush`, return `IndentCell` DTO (version, updatedAt).
- **`batch(dealerId, cycleId, CellBatchSaveRequest)`** — validate each cell against the LoadedCycle snapshot (version checked vs snapshot, not DB, inside one tx); collect `PendingWrite`; then save all valid ones; per-cell `ApiException` → `RejectedCell` with generated requestId. Returns `IndentBatchResult(saved, rejected)`.
- **`addLine(dealerId, cycleId, AddIndentLineRequest, idempotencyKey)`** —
  1. Idempotency replay (`OPERATOR_ADD_LINE = "addDealerIndentLine"`).
  2. Resolve + requireWritable.
  3. Product must exist, level FERT (422 `ERR_NOT_A_FERT`), active (422 `ERR_PRODUCT_INACTIVE`).
  4. Existing combination for dealer+product ACTIVE → 409 `ERR_LINE_EXISTS`; otherwise reuse or create (`comboId = "C-"+UUID`, tenant inherited from any existing combination of that dealer or "VECV", dim2Dimension "MARKET_DOMESTIC", note "Added by dealer during <cycleId>"), status ACTIVE.
  5. Reload cycle and render the new line; remember idempotent result.

  **It writes no `fact_planning` rows** — only the eligibility combination. The new line's cells read `null` until saved, which is why it immediately shows up in `submit-preview` as `LINES_WITHOUT_ENTRY`.
- **`requireEditablePeriod`**, `tenantFor`, `factId`, `toIndentCell`, `rejected` helpers; `PendingWrite` record.

**Business rules:** values are non-negative integers; optimistic locking is the concurrency contract (both JPA `@Version` and client `expectedVersion`); batch never fails whole-request for one bad cell (207 semantics).

---

## SubmissionService

**Purpose:** pre-submit validation and final task submission.

- **`preview(dealerId, cycleId)`** (readOnly) — computes totals; warning `LINES_WITHOUT_ENTRY` when blankLines > 0; status BLOCKED (not submittable) / HAS_WARNINGS / READY; recipient from parent org; returns taskId + task version.
- **`submit(dealerId, cycleId, SubmitRequest, idempotencyKey)`** — idempotency replay (`OPERATOR_SUBMIT = "submitDealerIndent"`); then sequential conflict checks (taskId match, version, already submitted, run closed, task locked, window closed); sets task status SUBMITTED and `submittedAt = LocalDate.now(Asia/Kolkata)`; `saveAndFlush`; remembers result.

**Business rule:** submission does NOT auto-close the run or notify other services — it only flips the dealer's task. Downstream CSM steps are separate tasks in the data model.

---

## IdempotencyStore (@Component)

- `ConcurrentHashMap<String, Object>` keyed by `operation|dealerId|cycleId|idempotencyKey`.
- `replay(...)` returns the prior result if present and of the expected type; `remember(...)` uses `putIfAbsent`.
- Null/blank keys are ignored (no-op).
- **Limitation:** in-memory only — lost on restart/redeploy; not safe across instances (single-node assumption).

---

## Dependency graph

```
Controllers
  ├─ LoginController → TokenService
  ├─ IdentityService ──────────── DimensionMemberRepository
  ├─ DealerCycleController → IdentityService, IndentReadService
  ├─ IndentLineController → IdentityService, IndentReadService, IndentCommandService
  │    (GET list · GET fert-options · POST addLine · PUT batch · PUT single-cell)
  └─ SubmissionController → IdentityService, SubmissionService

TokenService → AppUserRepository, UserRoleRepository, RoleRepository, DimensionMemberRepository,
               PasswordEncoder, app.auth.jwt-secret, app.auth.token-ttl-minutes
SubmissionService → CycleContextService, IndentReadService, WorkflowTaskRepository, IdempotencyStore
IndentCommandService → CycleContextService, IndentReadService, FactPlanningRepository,
                        PlanningCombinationRepository, DimensionMemberRepository, IdempotencyStore
IndentReadService → CycleContextService, PlanningCombinationRepository, DimensionMemberRepository,
                     FactPlanningRepository, WorkflowRunRepository, TimeBucketRepository, TimePeriodRepository
CycleContextService → DimensionMemberRepository, WorkflowRunRepository, WorkflowTaskRepository,
                       TimeBucketRepository, TimePeriodRepository
```
