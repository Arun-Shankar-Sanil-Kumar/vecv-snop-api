# Progress

| Task | Status | Priority | Note |
| --- | --- | --- | --- |
| [TASK-001](tasks/TASK-001-decimal-precision.md) | done | High | PostgreSQL 18.3 migration/rerun, fresh startup, decimal JPA round-trip, aggregate test, and full Maven suite passed. |
| [TASK-002](tasks/TASK-002-asm-cluster-moderation.md) | in-progress | High | No-DDL implementation now uses existing `user_scope` and `audit_log`; focused tests pass. Disposable pre-ASM database startup/verification remains outstanding. Do not touch the user-edited configured datasource. |