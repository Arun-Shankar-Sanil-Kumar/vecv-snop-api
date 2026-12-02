# TASK-002 Verification

derives-from: TASK-002-asm-cluster-moderation
date: 2026-10-30

## GREEN

- `AsmHappyFlowTest` passed with test-only average/ABP reference facts and verifies aggregate read, override, clear, submit, and reopen. The full Maven suite passed after this test was added.
- Added a reason-gating assertion: a 25% aggregate deviation at the default 10% tolerance requires a reason; supplying one clears the open-line condition.
- Red-green regression: a negative ASM quantity previously caused `CsmLineStateRepository.saveAndFlush` before the validation error. Validation now checks every requested period and quantity before saving line state or facts. `AsmOverrideServiceTest`, both focused ASM service tests, and the full Maven suite pass.
- Stale-write follow-up: controller tests cover optimistic-lock and uniqueness conflicts after the service transaction, reload the current line, and return 412 with its ETag when the version advanced. An unchanged version rethrows the original integrity failure. Clear follows the same conflict response path. Focused controller tests and the full Maven suite pass. See [TASK-002-stale-write.md](TASK-002-stale-write.md).
- Source review confirms `AsmModerationService.listLines` scopes FERTs to the assigned vertical and aggregates submitted dealer facts for the resolved cluster. Missing dealer facts default to zero in `line`.
- Filter red-green: dealer `ANY` retains FERTs with at least one selected dealer submission; `ALL` requires each selected dealer, while aggregate values remain the sum across all authorized dealers. Product facets use the existing `IndentReadService.toProductReference` mapping. Status filters AND-combine noentry, open exception, and stock aging; stock references are aggregated in one bulk query across direct cluster dealers. Explicit segment attributes are supported without inference.
- The focused `AsmModerationControllerTest`, `AsmModerationServiceTest`, and `IndentReadServiceDecimalAggregateTest` pass; `mvn -q test` passes for the complete suite. Touched production Java files report no IDE diagnostics.
- Lifecycle regression coverage now exercises cancelled-run rejection and reopen guards; write context locks the workflow run before its CSM task and rechecks run/task state before mutation. Reason thresholds use exact decimal comparison. Other regressions cover missing RSM profiles, named-constraint-only stale translation, fractional JSON quantity rejection, and core controller delegation. Latest `mvn -q test` passed: 39 reported tests, 0 failures, 0 errors, 1 skipped.
- Normal startup seed SQL defines `AnnualBusinessPlan` as a measure but does not insert ABP fact rows. The seeded reference-fact block lists operational stock, pipeline, Offtake, and Retail measures only.

## OPEN

- After the cycle-scan fix, `/cycles/current` succeeds on the local PostgreSQL 18 clone and selects `RUN-AUG-DOM` after skipping earlier open runs without CSM tasks. The focused `AsmCycleServiceTest` regression and full `mvn -q test` suite pass.
- `/me` succeeds when a temporary RSM member is added above `D-CSM-N` in the local clone. That fixture was removed immediately after verification, restoring the clone's original hierarchy; no startup seed or source database data was changed. The profile read still requires an RSM member in any future verification dataset.
- Live clone write dry-run passed: one W1 ASM override returned 200 and ETag `v1`; clear returned 200 and ETag `v2`, restoring the submitted aggregate display. Database checks showed all seven `DomDealerIndent` rows unchanged and no remaining `DomCsmIndent` fact. Submit returned `SUBMITTED` with zero open lines; reopen returned `IN_PROGRESS`, and the task was OPEN afterward.
- Scope probes returned 403 for an unassigned vertical and for the CSM token on dealer summary, line-read, and submit routes; a different cycle without an assigned CSM task returned 404. The assigned Sharma dealer read returned 200, the South Pune dealer's request for Sharma's North route returned 403, and a forged `cluster=D-CSM-S` query left the ASM lines response scoped to `D-CSM-N`.
- Real stale-write race on the isolated PostgreSQL clone: two concurrent first-write PUTs with the same `If-Match: "v0"` attempted W1 values 1 and 2. The database reported SQLState `23505` on `uk_csm_line_state_scope`; one request returned 200 and ETag `"v1"`, while the competing request returned 412 and ETag `"v1"` with the winner's W1=2 in its body. The temporary insert-delay trigger was removed with the raced clone during snapshot restoration.
- Live edit-versus-submit race on the isolated PostgreSQL clone passed. A temporary delayed `csm_line_state` update held the edit transaction; `pg_stat_activity` showed Submit waiting on a transaction ID with `pg_blocking_pids` pointing to the editing backend. The edit returned 200 with ETag `"v3"`; Submit returned 200 after waiting about 81 seconds. Persisted state was W1=3, and the task was submitted only after the edit transaction released its lock. Restored the clone from the fresh pre-race dump; verification confirmed the task OPEN, no CSM tables or delay function, and zero target CSM facts. Both temporary services were stopped and ports 55432/60291 were clear.
- A live edit-versus-submit race was not run: the retained clone snapshot predates `snop.csm_line_state`, so it cannot exercise the current write-lock path without rebuilding/reseeding a current-schema clone. An attempted start recovered the clone on alternate loopback port 55432; that temporary clone was then shut down. No source database was contacted.
- The local database was restored from the retained pre-test snapshot after verification; hierarchy, CSM task status, and dealer fact counts match the baseline. The app is stopped. The configured/source database remains untouched.

## DECISIONS

- 2026-10-30: User clarified that ASM-entered values are separate from dealer submissions and approved test-only mock average/ABP values as sufficient for development. Production average/ABP source integration is not a TASK-002 blocker.

## SCRATCH-ONLY

- Source database snapshot: `C:\Users\239494\AppData\Local\Temp\snop-postgres-before-task002-20261030-160056.dump`; local clone database `snop_verify` on `127.0.0.1:60326`. The application was run against the clone on port `60291`; health returned UP. Restore the clone from the retained snapshot after any fixture/data writes. Source database was not contacted by the verification app.
- Live API evidence is scratch-only: with the temporary local RSM fixture `/me` returned the North profile; `/cycles/current` returned `RUN-AUG-DOM`; override, clear, submit, and reopen succeeded; CSM dealer summary/line-read/submit routes and wrong-vertical probes were denied; assigned dealer read succeeded and cross-cluster dealer impersonation was denied. A forged cluster query did not change the ASM response scope. The local database was restored from the snapshot after these checks.
- A listener already occupies port 8081; it was not inspected further, stopped, or changed.