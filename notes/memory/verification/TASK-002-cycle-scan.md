derives-from: [verification/TASK-002-verify]
date: 2026-11-02
status: verified

# TASK-002 Cycle Scan Verification

## Transaction Gotcha

`AsmCycleService.current()` scans open runs. A run with no CSM task is an expected skip, but allowing the resulting runtime `ApiException` to cross the proxied transactional `CsmCycleContextService.resolve()` call marks the shared transaction rollback-only. Catching it in the caller does not clear that state; committing later fails with `UnexpectedRollbackException`.

`resolveForCycleScan()` handles only `ERR_TASK_NOT_FOUND` inside the context service boundary and returns an empty `Optional`. Other API errors still propagate. The cycle service continues using the same context owner and moves to the next open run.

## Verification

- Regression test places a taskless open run before a valid CSM run.
- Focused `AsmCycleServiceTest` and full `mvn -q test` pass.
- Local clone API check returned `/cycles/current` = `RUN-AUG-DOM`.
- `/me` returned the North profile after adding a temporary RSM member in the local clone. The row was removed after the check and the original cluster-to-region hierarchy restored.
- On the clone, a W1 override and clear succeeded with ETags `v0` to `v2`; dealer facts remained unchanged and no ASM fact remained after clear. Submit and reopen succeeded; the task returned OPEN.
- Wrong-vertical and CSM dealer summary/line-read/submit probes returned 403; a cycle without an assigned CSM task returned 404. The assigned dealer route returned 200, the South dealer's North-route request returned 403, and a forged cluster query did not change the North-scoped ASM response.
- After the run, the local clone was restored from the retained snapshot. Source database and startup seed scripts were not changed.
