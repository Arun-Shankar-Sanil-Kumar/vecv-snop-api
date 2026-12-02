**Task ID**: TASK-001
**Status**: done
**Owner**: Coder
**Priority**: High

## 1. Objective
Preserve four-decimal precision for planning facts and audit values from PostgreSQL storage through application reads and writes.

## 2. Acceptance Criteria (DoD)
- [x] `fact_planning.value`, `audit_log.old_value`, and `audit_log.new_value` use `NUMERIC(18,4)` in the application schema and standalone schema script.
- [x] A guarded, forward-only SQL migration upgrades existing integer columns before application startup, preserves current values, skips already-migrated columns, and fails on missing columns or unexpected types.
- [x] The migration can be rerun safely after partial deployment or retry; its deployment command and backup/lock considerations are documented. It is not run by Spring's every-start SQL initializer.
- [x] Seed scripts remain compatible with the numeric columns and include a decimal-valued fact that proves fractional precision is retained.
- [x] Java persistence, API DTOs, validation, read/write services, and calculations handle fractional values without integer conversion or truncation.
- [x] API JSON tests preserve fractional and integral values; a database-backed JPA test writes and reads back four fractional digits.
- [x] Fresh-database startup and migration plus rerun passed on PostgreSQL 18.3; value preservation and lock acquisition were checked.

## 3. Technical Approach
- **Mechanism**: Fresh databases use numeric DDL; existing databases use one guarded SQL migration executed as a deployment pre-start step. Represent decimal values with `BigDecimal` end to end.
- **Components**: `src/main/resources/db/schema.sql`; a new guarded migration under `src/main/resources/db/migration/`; the standalone schema in `new schema and insert scrips/vecv_sop_schema_identity_mandatory_only.sql`; seed SQL under `src/main/resources/db/`; `FactPlanning`; value-bearing DTOs and indent read/write services; focused persistence/API tests; deployment instructions.
- **Teardown**: Forward-only. Do not provide a down migration that truncates decimals. Recover a failed production rollout from a pre-migration database backup.

## 4. Verification Plan
- **Dry-run Gate**: Start once against a fresh database. Against a database initialized with the current integer schema and representative rows, back it up, run the migration before app startup, inspect column precision/scale, compare all old values, rerun the migration, then start/restart the app. Verify a four-decimal round-trip and repeat this on the target PostgreSQL major version while observing lock duration.
- **Test Case**: Add or extend migration, persistence, and API tests for exact integer preservation, idempotent rerun, exact four-decimal round trip, rejection of excess scale/precision, and decimal aggregate calculations.

## 5. Progress & Notes
- 2026-10-26: Added aggregate and database-backed JPA decimal round-trip tests. Focused and full Maven tests pass with the dedicated database test enabled; fresh startup, seed precision, PostgreSQL 18.3 migration/rerun, and lock acquisition were verified. See `notes/memory/verification/TASK-001-verify.md`.