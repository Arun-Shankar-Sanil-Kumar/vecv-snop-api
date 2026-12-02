---
derives-from: [research/decimal-precision-migration]
date: 2026-10-23
status: accepted
---

# ADR: Decimal Precision Migration

## Context

The application schema defines `fact_planning.value`, `audit_log.old_value`, and `audit_log.new_value` as `INTEGER`, while the standalone schema already uses `NUMERIC(18,4)`. The application sets `spring.sql.init.mode: always`, loads `db/schema.sql` on every startup, and disables Hibernate DDL. Editing only `CREATE TABLE IF NOT EXISTS` definitions will not change existing tables. Embedding an unverified PostgreSQL dollar-quoted `DO` block in Spring's every-start SQL initializer risks parser incompatibility and would couple the one-time upgrade to routine startup.

## Decision

Use one guarded, forward-only PostgreSQL migration script for existing databases, executed as a deployment pre-start step before the application starts. Do not run it through Spring's `schema-locations` on every boot and do not add Flyway/Liquibase.

The migration converts a target column only when its current type is `INTEGER`, using an explicit cast to `NUMERIC(18,4)`. It skips a column already declared with precision 18 and scale 4, and fails on missing columns or any other type. This makes reruns harmless and schema drift visible. Back up production data before first execution; test table-lock duration on a representative database. Integer values and nulls are preserved exactly. Values with more than four fractional digits are subject to PostgreSQL scale rounding and must be rejected by API validation if such input is not allowed.

For fresh databases, update `db/schema.sql` to create the three columns as `NUMERIC(18,4)`; the pre-start migration is only needed when upgrading a database that already has the integer schema. Keep the standalone schema in sync. Do not add an ORM or new migration dependency.

## Integration Contract

There is one upgrade mechanism: the guarded SQL migration, run once by the deployment procedure before app startup. The app's normal initializer continues to handle fresh-schema creation and seed loading. The migration must be safe to execute again if a deployment is retried. Its execution must not depend on Spring's SQL statement splitter.

## Components

- PostgreSQL: guarded migration for all three columns; fresh-install and standalone schema definitions.
- Seed scripts: decimal fixture demonstrating fractional storage.
- Java/API: `FactPlanning`, value-bearing DTOs, command/read services, validation, calculations, and focused persistence/API tests must use `BigDecimal` end to end.
- Operations: document the pre-start upgrade command and backup/lock considerations with the migration artifact.

## Teardown

This is forward-only. Do not provide a down migration that converts decimal values back to integers. Recovery after a failed production rollout is by restoring the pre-migration backup; a successful rollout keeps all original integer values exactly representable.

## Verification Gate

Run the migration against a representative integer-schema database and confirm all existing values are unchanged, metadata reports precision 18 and scale 4, and a second execution completes without changing data. Confirm a fresh database starts from the updated schema. Then exercise an API/persistence round-trip with four fractional digits and verify excess scale is rejected rather than silently rounded. Test migration execution and lock duration on the target PostgreSQL major before production rollout.

## Consequences and Open Validation

The chosen pre-start path avoids relying on Spring's handling of PostgreSQL `DO` blocks and avoids per-boot table locks. It adds an explicit deployment step that must be documented and run before upgrading the service. The research source is marked low confidence because no live PostgreSQL or web-search tool was available; target-version execution remains a task verification gate, not an assumed fact.