---
derives-from: [plan/tasks/TASK-002-asm-cluster-moderation, notes/memory/asm-cluster-moderation]
date: 2026-11-03
status: verified
---

# TASK-002 No-DDL Verification

## Environment

- PostgreSQL 17.9 local listener at `127.0.0.1:5432`.
- Disposable database: `snop_task002_verify_20261103`.
- Spring Boot ran on `127.0.0.1:60292` with process-local datasource overrides. The user-edited `application.yml` and configured QA datasource were not used or changed.
- App process was stopped after verification. The disposable database was left intact for inspection.

## GREEN

- Fresh startup initialized `snop.app_user`, `snop.audit_log`, and `snop.user_scope`; `information_schema` had no `csm_line_state` or `csm_vertical_assignment` tables or ASM-specific columns.
- Seed query returned CSM `U-C-CSMN`, anchor `D-CSM-N`, role `CSM`, and exactly one active `WF-DOMESTIC` PRODUCT grant: `P-VERT-HD`.
- Login succeeded. Decoded scope claims were cluster `D-CSM-N` and vertical `P-VERT-HD`; `/cycles/current` resolved `RUN-AUG-DOM`.
- `GET /asm/cycles/RUN-AUG-DOM/lines?vertical=HD` returned two assigned HD FERTs. `vertical=LMD` returned 403.
- Override with `If-Match: v0` returned 200 and `v1`, with reason persisted. Reusing `v0` returned 412 and the current line. Clear with the current ETag returned 200 and `v2`, with null reason and no active override.
- Two concurrent first writes to a second line using `v0` yielded exactly one 200 and one 412; both reported `v3`. Clear returned 200 and `v4` with no active override.
- `audit_log` contained the expected hashed scope key and OVERRIDE/CLEAR snapshots with old/new totals and reason. No `DomCsmIndent` fact remained after clear; the seeded `DomDealerIndent` facts remained present (7 rows, aggregate 37.3456 at verification).
- Submit returned `SUBMITTED`; reopen returned `IN_PROGRESS`, and `TK-CSM-N` was OPEN afterward.
- CSM token received 403 on a dealer summary route; dealer `U-D-SHARMA` continued to read its own summary successfully.
- Maven full suite: 42 tests, 0 failures, 0 errors, 1 skipped.

## Notes

- One initial line-read probe omitted the required `vertical` query parameter and received 500 from Spring's missing-parameter path. The corrected documented request succeeded; no code change was made for that malformed probe.
- No destructive cleanup was run against PostgreSQL. The verification database is intentionally retained.