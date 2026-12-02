# ASM / CSM API and DB Verification

This guide explains how to exercise the ASM/CSM moderation APIs and confirm the results in PostgreSQL. It is written for QA testers: first call the API, then use the matching read-only SQL query to check what the API stored or read.

All endpoints below run on the application base URL, for example `http://localhost:8080`. Except for `POST /login`, send the returned token as `Authorization: Bearer <token>`. Use the actual IDs returned by the API or found in the target database; examples such as user `U-C-CSMN`, cluster `D-CSM-N`, vertical code `HD`, vertical member `P-VERT-HD`, cycle `RUN-AUG-DOM`, and FERT `P-FERT-...` are sample data and may differ in QA.

## Suggested QA sequence

1. Call `POST /login` and save `token` from the response.
2. Call `GET /me` to confirm the token has an ASM/CSM cluster and vertical assignment.
3. Call `GET /cycles/current`; use its `cycleId` for the cycle-specific endpoints.
4. List lines, open a line, and keep the `ETag` response header for the next write.
5. Test an override or clear, then refresh the line and compare the database using the matching query below.
6. Check summary and submit/reopen only after verifying the task state and cutoff.

For `If-Match`, copy the full `ETag` header exactly, including quotes (for example `"v0"`). Reload the line after a `412 Precondition Failed` response; another request changed it after the version you read.

## Common responses to watch for

- `401 Unauthorized`: the login credentials are invalid, or a protected request has no valid bearer token.
- `403 Forbidden`: the token does not have an ASM/CSM role, or the requested cluster/vertical/FERT is outside the caller's assigned scope.
- `404 Not Found`: there is no accessible open cycle, or the FERT is not eligible in the assigned scope.
- `400 Bad Request`: a value or request shape is invalid. For override/clear, a missing `If-Match` is `428 Precondition Required`; an invalid ETag format is `400`.
- `412 Precondition Failed`: the ETag is valid but stale. Read the line again before deciding whether to repeat the write.
- `422 Unprocessable Entity`: validation failed, or submission is blocked because one or more lines remain open.

Current implementation note: `GET /asm/cycles/{cycleId}/lines` requires `vertical`. If it is omitted, the current handler may return `500 ERR_INTERNAL` instead of a client error. Always provide the vertical query parameter; a supplied but unassigned vertical returns `403`.

These queries check persisted configuration/state, not HTTP routing, JWT validation, or password comparison. Check the API response too. All tables are in schema `snop`.

## 1. `POST /login`

**Purpose:** Authenticate the user and issue a bearer token carrying role, cluster, and vertical claims. No bearer token is required.

**Request:** Send the database-backed user's `username` and password. The API checks the password against the stored password hash; a non-null hash alone does not prove that the password is correct.

```http
POST /login
Content-Type: application/json

{"username":"U-C-CSMN","password":"<password>"}
```

**Response:** On success, expect HTTP `200` with `token`, `tokenType` (`Bearer`), `expiresAt`, `userId`, `name`, and `roles`. Save the token and use it in the `Authorization` header for the remaining calls. Invalid credentials return `401`.

**DB check:** Confirm active credentials are configured, an ASM/CSM role exists, and the assigned cluster/vertical are active. This cannot verify the submitted password; successful HTTP 200 with a token does that.

```sql
SELECT u.user_id, u.is_active, (u.password_hash IS NOT NULL) AS password_configured,
       array_agg(DISTINCT r.code) FILTER (WHERE r.code IS NOT NULL) AS roles,
       c.member_id AS cluster_id, c.level AS cluster_level, c.is_active AS cluster_active,
       v.member_id AS vertical_id, v.code AS vertical_code, v.level AS vertical_level,
       v.is_active AS vertical_active
FROM snop.app_user u
LEFT JOIN snop.user_role ur ON ur.app_user = u.user_id
LEFT JOIN snop.app_role r ON r.role_id = ur.app_role
LEFT JOIN snop.dimension_member c ON c.member_id = u.anchor_member
LEFT JOIN snop.user_scope us ON us.app_user = u.user_id AND us.app_role = 'R-CSM'
 AND us.workflow = 'WF-DOMESTIC' AND us.dimension = 'PRODUCT' AND us.is_active
LEFT JOIN snop.dimension_member v ON v.member_id = us.dimension_member
WHERE u.user_id = 'U-C-CSMN'
GROUP BY u.user_id, u.is_active, u.password_hash, c.member_id, c.level, c.is_active,
         v.member_id, v.code, v.level, v.is_active;
```

Expected: active user, `CSM` or `ASM` in roles, cluster level `CLUSTER`, vertical level `VERTICAL`, and active scope members. For the demo CSM user, the role is normally `CSM`.
## 2. `GET /me`

**Purpose:** Return the caller's profile, assigned cluster, vertical, and optional reporting manager. The profile's `role` field is `ASM`; authorization roles are the token's role codes.

**Request:** `GET /me` with a bearer token and no request body. This is the moderation profile endpoint. Its response contains `userId`, `displayName`, `role`, `cluster` (`id` and `name`), `verticals`, and optional `reportsTo` (`name`, `role`, and `region`). The profile's display `role` is currently the literal `ASM`; it is not the role list used for authorization. An invalid or incomplete ASM/CSM scope is denied with `403`.

There is also a separate `GET /users/me` endpoint for the general signed-in user/dealer identity. It returns `userId`, `displayName`, `dealerMemberId`, `dealerCode`, `dealerName`, and `roles`. For an ASM/CSM token, the dealer fields can be `null` because the moderation token does not have a dealer assignment. Use `/me` when checking the moderation cluster and vertical assignment; `/users/me` does not return those moderation assignments.

**DB check:** Confirm the profile scope configured for this user.

```sql
SELECT u.user_id, u.display_name, c.member_id AS cluster_id, c.name AS cluster_name,
       v.member_id AS vertical_id, v.code AS vertical_code, v.name AS vertical_name
FROM snop.app_user u
JOIN snop.dimension_member c ON c.member_id = u.anchor_member AND c.level = 'CLUSTER' AND c.is_active
JOIN snop.user_scope us ON us.app_user = u.user_id AND us.app_role = 'R-CSM'
 AND us.workflow = 'WF-DOMESTIC' AND us.dimension = 'PRODUCT' AND us.is_active
JOIN snop.dimension_member v ON v.member_id = us.dimension_member AND v.level = 'VERTICAL' AND v.is_active
WHERE u.user_id = 'U-C-CSMN';
```

Expected: one row with the cluster and vertical returned by `/me` and carried in the login token.
## 3. `GET /cycles/current`

**Purpose:** Find the newest open run with a CSM cluster task and time buckets; return its ID, periods, and cutoff.

**Request:** `GET /cycles/current` with a bearer token and no body. It searches open cycles and returns the first cycle the caller is allowed to access.

**Response:** Expect `cycleId`, `label`, `planningMonth`, `periods`, `closesAt`, `state`, and `tolerancePct`. Use the returned `cycleId` in the later `/asm/cycles/{cycleId}/...` calls. If no open cycle is available to this cluster, the API returns `404`; if the cycle has no configured periods, it returns a conflict error.

**DB check:** The newest row should match the API's `cycleId`; `period_count` must be greater than zero.

```sql
SELECT wr.workflow_run_id AS cycle_id, wr.status AS run_status, wr.started_at,
       wt.task_id, wt.status AS task_status, wt.cutoff_date, COUNT(tb.id) AS period_count
FROM snop.workflow_run wr
JOIN snop.workflow_task wt ON wt.workflow_run = wr.workflow_run_id
 AND wt.workflow_step = 'DS-2' AND wt.task_scope_level = 'Cluster'
 AND wt.scope_dim1_member = 'D-CSM-N'
LEFT JOIN snop.time_bucket tb ON tb.workflow_run = wr.workflow_run_id
WHERE wr.status = 'OPEN'
GROUP BY wr.workflow_run_id, wr.status, wr.started_at, wt.task_id, wt.status, wt.cutoff_date
ORDER BY wr.started_at DESC;
```
## 4. `GET /asm/cycles/{cycleId}/lines?vertical=...`

**Purpose:** List active FERTs eligible through dealers in the assigned cluster/vertical, with submitted dealer aggregates and moderation state. Supports paging and filters.

**Request:** `GET /asm/cycles/{cycleId}/lines?vertical=HD` with a bearer token. `vertical` is required and must be the assigned vertical's code (for example `HD`). Optional query parameters are `q`, `subVertical`, `fert`, `segment`, `mpg`, `tonnage`, `fuel`, `cabin`, `status`, `dealer`, `dealerMatch`, `page`, and `pageSize`. Repeat list parameters to send more than one value, for example `&fert=P-FERT-1&fert=P-FERT-2`. Page numbering starts at 1; the default is page 1 with 50 rows, and `pageSize` can be at most 500. `dealerMatch` accepts `ALL` or `ANY`; `segment` accepts `R`, `S`, or `D`; `cabin` accepts `AC` or `NONAC`; `status` accepts `NOENTRY`, `EXCEPTION`, `AGED60`, `AGED90`, or `AGED180`.

The response includes cycle/scope details, editability and paging fields (`page`, `pageSize`, `total`), plus `lines`. Each line includes its FERT code, description, per-period submitted/current values, grand totals, override/reason state, version, and whether it is open. Supply `vertical` every time. A different vertical is rejected with `403`.

**DB check:** Compare eligible FERTs and submitted totals. This query checks base scope, not optional filters or pagination.

```sql
WITH eligible AS (
  SELECT DISTINCT p.member_id, p.name FROM snop.planning_combination pc
  JOIN snop.dimension_member d ON d.member_id = pc.dim2_member
  JOIN snop.dimension_member p ON p.member_id = pc.dim1_member
  WHERE pc.status = 'ACTIVE' AND d.parent = 'D-CSM-N' AND d.level = 'DEALER' AND d.is_active
    AND p.parent = 'P-VERT-HD' AND p.level = 'FERT' AND p.is_active
), submitted AS (
  SELECT f.dim1_member AS fert_id, SUM(f.value) AS submitted_total
  FROM snop.fact_planning f
  JOIN snop.workflow_task dt ON dt.workflow_run = f.workflow_run
   AND dt.scope_dim1_member = f.dim2_member AND dt.task_scope_level = 'Dealer'
   AND dt.status = 'SUBMITTED'
  WHERE f.workflow_run = 'RUN-AUG-DOM' AND f.measure = 'DomDealerIndent'
  GROUP BY f.dim1_member
)
SELECT e.member_id AS fert_code, e.name, COALESCE(s.submitted_total, 0) AS submitted_grand
FROM eligible e LEFT JOIN submitted s ON s.fert_id = e.member_id ORDER BY e.member_id;
```

Expected: returned FERTs are within the API's list; each `submitted_grand` matches the response aggregate.
## 5. `GET /asm/cycles/{cycleId}/lines/{fertCode}`

**Purpose:** Read one authorized FERT line's period values, current/submitted totals, reason, and ETag for concurrency-safe writes.

**Request:** `GET /asm/cycles/{cycleId}/lines/{fertCode}` with a bearer token. The FERT must be in the caller's assigned cluster and vertical.

**Response:** The body contains the line and its period values. The response header contains an `ETag` such as `"v3"`. Keep that exact header value and pass it as `If-Match` on the next override or clear. A new line with no audit events starts at version `0` (`"v0"`).

**DB check:** Compare period values. `W1` is sequence 1; the ETag version is the latest matching `audit_log.id` (or 0 before the first event).

```sql
WITH dealer AS (
  SELECT f.period, SUM(f.value) AS value FROM snop.fact_planning f
  JOIN snop.workflow_task dt ON dt.workflow_run = f.workflow_run
   AND dt.scope_dim1_member = f.dim2_member AND dt.task_scope_level = 'Dealer' AND dt.status = 'SUBMITTED'
  WHERE f.workflow_run = 'RUN-AUG-DOM' AND f.measure = 'DomDealerIndent'
    AND f.dim1_member = 'P-FERT-...' GROUP BY f.period
), state AS (
  SELECT id AS api_version, note::jsonb->>'reason' AS reason
  FROM snop.audit_log
  WHERE workflow_run = 'RUN-AUG-DOM' AND fact_planning LIKE 'ASM-%'
    AND note::jsonb->>'cluster' = 'D-CSM-N'
    AND note::jsonb->>'vertical' = 'P-VERT-HD'
    AND note::jsonb->>'fert' = 'P-FERT-...'
  ORDER BY id DESC LIMIT 1
)
SELECT tb.sequence_no, tb.period, COALESCE(d.value, 0) AS submitted,
       COALESCE(c.value, COALESCE(d.value, 0)) AS current_value,
       st.reason, COALESCE(st.api_version, 0) AS api_version
FROM snop.time_bucket tb
LEFT JOIN dealer d ON d.period = tb.period
LEFT JOIN snop.fact_planning c ON c.workflow_run = tb.workflow_run
 AND c.measure = 'DomCsmIndent' AND c.period = tb.period
 AND c.dim1_member = 'P-FERT-...' AND c.dim2_member = 'D-CSM-N'
LEFT JOIN state st ON TRUE
WHERE tb.workflow_run = 'RUN-AUG-DOM' ORDER BY tb.sequence_no;
```
## 6. `PUT /asm/cycles/{cycleId}/lines/{fertCode}/override`

**Purpose:** Set whole-unit period overrides and an optional reason. Requires the latest line ETag in `If-Match`; dealer facts are not overwritten.

**Request:** `PUT /asm/cycles/{cycleId}/lines/{fertCode}/override` with a bearer token, the line's latest `If-Match` header, and a JSON body. Keys in `values` are period aliases such as `W1`, `W2`, `W3`, `W4`, `AUG`, and `SEP`; quantities must be non-negative whole numbers. A `null` quantity resets that period to its submitted dealer value. Omit `reason` to keep the current reason; send a string to set it or `null` to clear it.

```http
PUT /asm/cycles/RUN-AUG-DOM/lines/P-FERT-.../override
Authorization: Bearer <token>
If-Match: "v0"
Content-Type: application/json

{"values":{"W1":125,"W2":null},"reason":"Adjusted after dealer review"}
```

**Response:** A successful write returns HTTP `200`, the updated line, and a new `ETag`. A missing `If-Match` returns `428`, an invalid ETag format returns `400`, and a stale version returns `412` with the current line and ETag; reload before retrying. The API accepts a changed total without a reason, but the line remains `open` when the deviation requires explanation. A line with `open: true` must be resolved before submission.

**DB check:** After HTTP 200, requested changed values should appear as `DomCsmIndent`; the latest audit event holds the reason/version. Values equal to submitted may have no fact row.

```sql
SELECT tb.sequence_no, tb.period, f.value AS csm_override,
       latest.id AS db_version, latest.note::jsonb->>'reason' AS reason,
       latest.note::jsonb->>'operation' AS operation
FROM snop.time_bucket tb
LEFT JOIN snop.fact_planning f ON f.workflow_run = tb.workflow_run
 AND f.measure = 'DomCsmIndent' AND f.period = tb.period
 AND f.dim1_member = 'P-FERT-...' AND f.dim2_member = 'D-CSM-N'
LEFT JOIN LATERAL (
  SELECT id, note FROM snop.audit_log
  WHERE workflow_run = 'RUN-AUG-DOM' AND fact_planning LIKE 'ASM-%'
    AND note::jsonb->>'cluster' = 'D-CSM-N'
    AND note::jsonb->>'vertical' = 'P-VERT-HD'
    AND note::jsonb->>'fert' = 'P-FERT-...'
  ORDER BY id DESC LIMIT 1
) latest ON TRUE
WHERE tb.workflow_run = 'RUN-AUG-DOM'
ORDER BY tb.sequence_no;
```
## 7. `DELETE /asm/cycles/{cycleId}/lines/{fertCode}/override`

**Purpose:** Clear overrides and reason, reverting values to dealer aggregates. Requires the latest `If-Match` ETag.

**Request:** `DELETE /asm/cycles/{cycleId}/lines/{fertCode}/override` with a bearer token and the current `If-Match` header. There is no request body.

**Response:** On success, HTTP `200` returns the refreshed line and a new ETag. Period values return to the submitted dealer amounts and the reason is cleared. If the ETag is stale, expect `412`; refresh the line and retry only if the clear is still intended.

**DB check:** After HTTP 200, there should be no scoped CSM fact rows; the append-only audit log retains the clear event and line version.

```sql
SELECT (SELECT COUNT(*) FROM snop.fact_planning f
        WHERE f.workflow_run = 'RUN-AUG-DOM' AND f.measure = 'DomCsmIndent'
          AND f.dim1_member = 'P-FERT-...' AND f.dim2_member = 'D-CSM-N') AS remaining_override_facts,
       event.id AS db_version, event.note::jsonb->>'reason' AS reason,
       event.note::jsonb->>'operation' AS operation
FROM LATERAL (
  SELECT id, note FROM snop.audit_log
  WHERE workflow_run = 'RUN-AUG-DOM' AND fact_planning LIKE 'ASM-%'
    AND note::jsonb->>'cluster' = 'D-CSM-N'
    AND note::jsonb->>'vertical' = 'P-VERT-HD'
    AND note::jsonb->>'fert' = 'P-FERT-...'
  ORDER BY id DESC LIMIT 1
) event;
```

Expected: `remaining_override_facts = 0`, `reason IS NULL`, `operation = 'CLEAR'`.
## 8. `GET /asm/cycles/{cycleId}/summary`

**Purpose:** Return CSM task status/cutoff, total and submitted dealer counts, visible line count, and open-line count.

**Request:** `GET /asm/cycles/{cycleId}/summary` with a bearer token and no body.

**Response:** Expect `cycleId`, `clusterId`, `vertical`, task `status`, `closesAt`, `totalDealers`, `submittedDealers`, `lineCount`, and `openLines`. `openLines` counts lines still needing a moderation decision/reason; it is the key field to check before trying to submit.

**DB check:** Verify task and dealer counts below. Compare `lineCount` to eligible FERT count in query 4. `openLines` is derived from each line's override deviation, configured tolerance, and reason; cross-check line responses where `open` is true.

```sql
SELECT wt.task_id, wt.status AS task_status, wt.cutoff_date, wt.submitted_at, wr.status AS run_status,
 (SELECT COUNT(*) FROM snop.dimension_member d
  WHERE d.parent = 'D-CSM-N' AND d.level = 'DEALER' AND d.is_active) AS total_dealers,
 (SELECT COUNT(DISTINCT dt.scope_dim1_member) FROM snop.workflow_task dt
  JOIN snop.dimension_member d ON d.member_id = dt.scope_dim1_member
  WHERE dt.workflow_run = wt.workflow_run AND dt.task_scope_level = 'Dealer'
   AND dt.status = 'SUBMITTED' AND d.parent = 'D-CSM-N' AND d.level = 'DEALER' AND d.is_active) AS submitted_dealers
FROM snop.workflow_task wt JOIN snop.workflow_run wr ON wr.workflow_run_id = wt.workflow_run
WHERE wt.workflow_run = 'RUN-AUG-DOM' AND wt.workflow_step = 'DS-2'
 AND wt.task_scope_level = 'Cluster' AND wt.scope_dim1_member = 'D-CSM-N';
```
## 9. `POST /asm/cycles/{cycleId}/submit`

**Purpose:** Submit the CSM task when no exception line remains open. A successful request sets task status to `SUBMITTED` and stamps `submitted_at`.

**Request:** `POST /asm/cycles/{cycleId}/submit` with a bearer token and a JSON body containing the assigned vertical code. This body is required by the current API.

```http
POST /asm/cycles/RUN-AUG-DOM/submit
Authorization: Bearer <token>
Content-Type: application/json

{"vertical":"HD"}
```

**Response:** Success returns HTTP `200` with the task ID, status `SUBMITTED`, submission time, cutoff, and `openLines: 0`. Submission is rejected if the cycle is no longer writable or any line remains open (unprocessable request). A wrong vertical is forbidden; a missing vertical is a bad request.

**DB check:** Run after HTTP 200; expect `SUBMITTED`, non-null timestamp, and the run to remain open unless separately closed.

```sql
SELECT wt.task_id, wt.status, wt.submitted_at, wt.cutoff_date, wr.status AS run_status
FROM snop.workflow_task wt JOIN snop.workflow_run wr ON wr.workflow_run_id = wt.workflow_run
WHERE wt.workflow_run = 'RUN-AUG-DOM' AND wt.workflow_step = 'DS-2'
 AND wt.task_scope_level = 'Cluster' AND wt.scope_dim1_member = 'D-CSM-N';
```
## 10. `POST /asm/cycles/{cycleId}/reopen`

**Purpose:** Reopen a submitted CSM task before cutoff so it can be edited and submitted again. The API response status is `IN_PROGRESS`.

**Request:** `POST /asm/cycles/{cycleId}/reopen` with a bearer token and the same required JSON body used for submit: `{"vertical":"HD"}`. The task must already be submitted, and the cycle must still be before cutoff.

**Response:** Success returns HTTP `200` with status `IN_PROGRESS` and `submittedAt: null`. A task that is not currently submitted returns a conflict. A closed run or elapsed cutoff prevents reopening.

**DB check:** After HTTP 200, expect task status `OPEN` and a cleared `submitted_at`.

```sql
SELECT task_id, status, submitted_at, cutoff_date
FROM snop.workflow_task
WHERE workflow_run = 'RUN-AUG-DOM' AND workflow_step = 'DS-2'
 AND task_scope_level = 'Cluster' AND scope_dim1_member = 'D-CSM-N';
```
