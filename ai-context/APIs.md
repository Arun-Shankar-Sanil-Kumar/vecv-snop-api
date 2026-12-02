# APIs — vecv-snop-api

All endpoints require `Authorization: Bearer <jwt>` except `/login`, `/actuator/health`, `/actuator/info`, `/error`.
Every business endpoint takes `{dealerId}` + `{cycleId}` path variables; `IdentityService.authorize(jwt, dealerId)` runs first and enforces the token's `dealer_member_id` claim matches `{dealerId}` (unless the token is an admin without a dealer claim).
Error responses are a uniform `ApiError` JSON with headers `X-Request-Id` and `X-Error-Code`.

---

## LoginController

**Path:** `/login` (no leading prefix, permitAll — the only business endpoint that does not require a JWT)
**Purpose:** exchange username/password for a short-lived bearer token.

### POST `/login`
- **Auth:** none (permitAll); credentials checked server-side.
- **Body:** `LoginRequest { username, password }` (`@NotBlank` both → 422 `ERR_VALIDATION`).
- **Behavior:** username = `app_user.user_id`; password verified with BCrypt against `app_user.password_hash`. Unknown user / wrong password / inactive user / missing hash all return the same **401 `ERR_INVALID_CREDENTIALS`** (no user enumeration).
- **Response:** `LoginResponse { token, tokenType: "Bearer", expiresAt (Instant), userId, name, roles[] }`.
- **Claims minted:** `sub` = user_id, `name`, `roles` = role **codes** from `user_role`→`role` (fallback `["DEALER"]` if none), `dealer_member_id` **only if** the id parsed from `app_user.anchor_member_scope` (text before `" ("`) is a `DimensionMember` at level `LVL-DOM-DEAL` — admins/CSMs keep a null claim so the admin bypass keeps working. `iat`/`exp` = now / now+`app.auth.token-ttl-minutes` (10).
- **Service:** `TokenService.login`.

---

## IdentityController

**Path prefix:** `/users`
**Purpose:** expose the authenticated principal resolved from the JWT.

### GET `/users/me`
- **Auth:** authenticated; no dealer-scoping.
- **Response:** `CurrentUser { userId, displayName, dealerMemberId, dealerCode, dealerName, roles[] }`
  - `dealerCode` prefers `DimensionMember.sourceCode`, falls back to `code`.
- **Service:** `IdentityService.currentUser(jwt)`.

---

## DealerCycleController

**Path prefix:** `/dealers/{dealerId}/cycles/{cycleId}`
**Purpose:** aggregate dashboard header for one dealer's cycle.

### GET `/summary`
- **Auth:** `authorize(jwt, dealerId)`.
- **Response:** `DealerCycleSummary`
  - `cycleId`, `cycleLabel` ("S&OP · <base period label>"), `dealer {code,name}`, `status` (`DRAFT|SUBMITTED|LOCKED|CLOSED`), `closesAt`, `lines`, `totals { months[{periodId,label,value}], blankLines }`, `permissions {canEdit, canAddFert, canSubmit}`, `taskId`, `version`.
- **Service:** `IndentReadService.summary` → `CycleContextService.resolve` + fact loading.
- **Status mapping:** run CLOSED → `CLOSED`; task SUBMITTED → `SUBMITTED`; task EXPIRED/CANCELLED → `LOCKED`; otherwise `DRAFT`. `permissions.*` are all equal to `context.writable`.

---

## IndentLineController

**Path prefix:** `/dealers/{dealerId}/cycles/{cycleId}/indent-lines`
**Purpose:** read and edit the dealer's product lines (grid) and per-period cells.

### GET `/` (list)
- **Query params:** `page` (default 0), `size` (1–500, default 50), `sort` (`field,asc|desc`, default `lineId,asc`), `search` (code/name/memberId contains), `includeReference` (default true), `collapsedGroups` (list; `pipeline` suppresses pipeline breakdown).
- **Paging is in-memory** (assemble all lines → filter → sort → subList). Invalid paging → 400 `ERR_BAD_PAGING`.
- **Response:** `IndentLinePage { page, size, totalElements, totalPages, items[IndentLine] }`.
- **IndentLine:** `lineId` ("line-"+product code), `product` reference (fertCode, description, model, mpg, eicherSegment, subVertical, tonnage, fuel, application, acType — derived by parsing name/attributes), stock + aging breakdown, livePos (opening + LivePO), pipeline (confirmed/FA/FC/hot), offTakeL3 + trend(L3/L6/L12/LYSM), retailL3 + trend, lastCycle (previous run total), `periods[IndentPeriodCell{periodId,label,value,wasValue,editable,version}]`, `version` (max cell version).
- **Service:** `IndentReadService.list`.

### GET `/fert-options` (addable FERT catalog)
- **Query params:** `search` (optional; code/name/memberId contains).
- **Behavior:** returns every **active** FERT product (`dimension` = `PRODUCT`, `level` = `LVL-FERT`) annotated with whether *this* dealer can still add it. `canAdd` is `false` only when an ACTIVE `planning_combination` already exists for the dealer; products sitting at `PROPOSED` or `RETIRED` report `canAdd: true` because the add-line POST reactivates them instead of failing. Top-level `canAddFert` mirrors `summary.permissions.canAddFert` (cycle-level writable). Sorted by `fertCode` ascending. No paging — the catalog is small and stable.
- **Response:** `FertOptions { cycleId, canAddFert, totalElements, items[ FertOption { productMemberId, product, canAdd } ] }` where `product` is the same `ProductReference` used on an indent line.
- **Service:** `IndentReadService.fertOptions` → `CycleContextService.resolve` + `DimensionMemberRepository.findByDimensionAndLevel("PRODUCT", "LVL-FERT")` − the dealer's ACTIVE combinations.
- **Note:** this is the **only** endpoint that discovers addable products. The `search` param on `GET /` filters the dealer's *existing* lines and cannot surface candidates.

### POST `/` (add line)
- **Headers:** `Idempotency-Key` (required).
- **Body:** `AddIndentLineRequest { productMemberId }` (`@NotBlank`) — the **dimension member id** (`P-FERT-BUS1`), *not* the product code (`STARBUS-U`); this is the reverse of the `line-<code>` form used elsewhere.
- **Behavior:** idempotent replay → same response if key seen; validates product is FERT (`LVL-FERT`) and active; rejects duplicates (ACTIVE combination) with 409 `ERR_LINE_EXISTS`; reactivates/creates `PlanningCombination` (status ACTIVE, tenant inherited or "VECV").
- **Effect:** creates the line's *eligibility* only — **no `fact_planning` rows are written**, so every cell reads `null` until the dealer saves one. A freshly added line therefore triggers the `LINES_WITHOUT_ENTRY` warning in `submit-preview`.
- **Response:** 201 + `Location: /dealers/{d}/cycles/{c}/indent-lines/{lineId}` + `IndentLine`.
- **Service:** `IndentCommandService.addLine`.

### PUT `/batch`
- **Body:** `CellBatchSaveRequest { cells: BatchCell{lineId,periodId,value≥0,expectedVersion≥0}[] }` (`@NotEmpty`).
- **Behavior:** each cell independently validated (product resolution, period in horizon + editable/not locked, version match vs snapshot) — invalid cells go to `rejected[]` with an `ApiError`; valid cells saved. Partial success → **HTTP 207 MULTI_STATUS**; all saved → 200.
- **Response:** `IndentBatchResult { saved[IndentCell], rejected[RejectedCell] }`.
- **Service:** `IndentCommandService.batch`.

### PUT `/{lineId}/cells/{periodId}` (single cell)
- **Body:** `CellSaveRequest { value ≥0, expectedVersion ≥0 }`.
- **Behavior:** create (expectedVersion must be 0) or update with optimistic-lock check → 409 `ERR_VERSION_CONFLICT` on mismatch; 409 `ERR_CELL_LOCKED` for locked period; 422 `ERR_PERIOD_NOT_IN_CYCLE` for unknown period.
- **Response:** `IndentCell { factId, measure, periodId, productMemberId, orgMemberId, value, version, updatedAt }`.
- **Service:** `IndentCommandService.saveCell`.

---

## SubmissionController

**Path prefix:** `/dealers/{dealerId}/cycles/{cycleId}`
**Purpose:** validate and submit the dealer's indent.

### GET `/submit-preview`
- **Response:** `SubmitPreview { status (READY|HAS_WARNINGS|BLOCKED), lines, totals, warnings[{code,message,lineCount}], recipient, reopenUntil (=closesAt), taskId, version }`.
  - Warning `LINES_WITHOUT_ENTRY` when blankLines > 0 ("go up as zero").
  - BLOCKED when run not OPEN, task not OPEN, or now > closesAt.
- **Service:** `SubmissionService.preview`.

### POST `/submit`
- **Headers:** `Idempotency-Key` (required).
- **Body:** `SubmitRequest { taskId, expectedVersion }`.
- **Checks (409 conflicts):** `ERR_TASK_MISMATCH`, `ERR_VERSION_CONFLICT`, `ERR_ALREADY_SUBMITTED`, `ERR_CYCLE_CLOSED`, `ERR_TASK_LOCKED`, `ERR_WINDOW_CLOSED`.
- **Effect:** task → SUBMITTED, `submitted_at` = today (Asia/Kolkata).
- **Response:** `SubmitResult { taskId, status: "SUBMITTED", submittedAt (Instant), recipient, reopenUntil }`.
- **Service:** `SubmissionService.submit` (idempotent).

---

## Operations (Actuator)

- `GET /actuator/health`, `GET /actuator/info` — permitAll.
- No other actuator endpoints exposed.

## DTO groups (api/dto)

- `IdentityDtos` — CurrentUser
- `LoginDtos` — LoginRequest, LoginResponse
- `CycleDtos` — DealerReference, MonthTotal, CycleTotals, Permissions, DealerCycleSummary
- `IndentDtos` — ProductReference, DealerStockBreakdown, LivePosBreakdown, PipelineBreakdown, TrendBreakdown, IndentPeriodCell, IndentLine, IndentLinePage, IndentCell, RejectedCell, IndentBatchResult, **FertOption, FertOptions**, AddIndentLineRequest, CellSaveRequest, CellBatchSaveRequest, BatchCell
- `SubmissionDtos` — SubmissionWarning, SubmitPreview, SubmitRequest, SubmitResult
- `error/ApiError`, `error/ApiException`, `error/GlobalExceptionHandler`

## Error contract (GlobalExceptionHandler)

| Exception | HTTP | errorCode | category |
|---|---|---|---|
| `ApiException` | (factory-set) | as thrown | CLIENT_FAULT / AUTHENTICATION / AUTHORIZATION / CONFLICT / DOMAIN_FAULT / SERVER_FAULT |
| `MethodArgumentNotValidException` | 422 | ERR_VALIDATION | CLIENT_FAULT (+ fieldErrors) |
| Unreadable body / type mismatch / missing header / wrong method | 400 | ERR_BAD_REQUEST | CLIENT_FAULT |
| Optimistic lock / data integrity | 409 | ERR_OPTIMISTIC_LOCK | CONFLICT |
| No resource | 404 | ERR_NOT_FOUND | CLIENT_FAULT |
| Anything else | 500 | ERR_INTERNAL | SERVER_FAULT (logged) |

Auth failures from the security filter chain (401/403) use the same `ApiError` shape but are produced by `SecurityConfig` handlers (`ERR_UNAUTHENTICATED` / `ERR_FORBIDDEN`).

## Postman collection

`VECVplan_Dealer_Indent_Postman_Collection.json` — folders: Identity (includes **Log in**), Dealer indent, Submission. Run `POST /login` first (or mint out-of-band with `jwt-token.ps1`); the login test script stores the fresh token in the `bearerToken` collection variable.

The collection covers all **10** business requests (login, /users/me, summary, list, **fert-options**, add-line, single-cell, batch, submit-preview, submit). **List addable FERT options** should be run before **Add a FERT line**: its test script stores the first addable `productMemberId` in the collection variable of the same name, so the add request works unchanged.
