derives-from: [verification/TASK-002-verify]
date: 2026-11-02
status: accepted

# TASK-002 Stale Persistence Conflict

## Gotcha

An explicit `If-Match` mismatch is detected before persistence and can carry the current `AsmLine` directly. A concurrent update can instead fail at `saveAndFlush` with `ObjectOptimisticLockingFailureException`; two first-time writes can also collide on the unique `CsmLineState` scope and raise `DataIntegrityViolationException`.

These exceptions leave the transactional service before the controller receives them, so the controller must reload the line after rollback. Return 412 with that line and its ETag only when its ETag differs from the request's `If-Match`. If the ETag did not advance, rethrow the original persistence exception so unrelated integrity errors are not mislabeled as stale writes.

## Verification

- Controller tests cover optimistic-lock and integrity conflicts with an advanced line version.
- Clear uses the same handling for optimistic-lock conflicts.
- An integrity conflict with no version change is rethrown unchanged.
- `AsmModerationControllerTest` and full `mvn -q test` pass.
- Live PostgreSQL clone race: two concurrent first-write PUTs used `If-Match: "v0"` with W1 values 1 and 2. The database logged SQLState `23505` for `uk_csm_line_state_scope`; the value-1 request returned 412 with ETag `"v1"` and the current line showing W1=2, while the value-2 request returned 200 with ETag `"v1"`. This exercises the real persistence-conflict path, not a mocked exception.
- The temporary insert-delay trigger and raced clone were removed when the retained snapshot was restored. The restored `snop_verify` clone has `TK-CSM-N` OPEN and predates `snop.csm_line_state`; the configured/source database was not contacted.
