---
topic: PostgreSQL decimal precision migration
slug: decimal-precision-migration
updated: 2026-10-23
confidence: low
reference-impl: NONE FOUND — unverified
---

# Claim

The integer values in the three requested columns can be cast exactly to `NUMERIC(18,4)`. A guarded migration can be rerun: convert a column only while its catalog type is `integer`, do nothing when it is already `numeric(18,4)`, and fail for missing columns or unexpected types. This protects against silently treating a different schema as the expected starting point.

A candidate migration body for PostgreSQL is:

```sql
DO $decimal_precision$
DECLARE
    target RECORD;
    current_data_type TEXT;
    current_precision INTEGER;
    current_scale INTEGER;
BEGIN
    FOR target IN
        SELECT * FROM (VALUES
            ('fact_planning', 'value'),
            ('audit_log', 'old_value'),
            ('audit_log', 'new_value')
        ) AS targets(table_name, column_name)
    LOOP
        SELECT data_type, numeric_precision, numeric_scale
          INTO current_data_type, current_precision, current_scale
          FROM information_schema.columns
         WHERE table_schema = 'snop'
           AND table_name = target.table_name
           AND column_name = target.column_name;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'Missing column snop.%.%',
                target.table_name, target.column_name;
        ELSIF current_data_type = 'integer' THEN
            EXECUTE format(
                'ALTER TABLE %I.%I ALTER COLUMN %I TYPE NUMERIC(18,4) USING %I::NUMERIC(18,4)',
                'snop', target.table_name, target.column_name, target.column_name
            );
        ELSIF current_data_type = 'numeric'
              AND current_precision = 18
              AND current_scale = 4 THEN
            NULL;
        ELSE
            RAISE EXCEPTION 'Unexpected type for snop.%.%: %, precision %, scale %',
                target.table_name, target.column_name,
                current_data_type, current_precision, current_scale;
        END IF;
    END LOOP;
END;
$decimal_precision$;
```

The conversion is exact for values currently stored as PostgreSQL `INTEGER`; nulls remain null. `NUMERIC(18,4)` permits 14 integral digits and 4 fractional digits. PostgreSQL can round inputs with more than four fractional digits to the declared scale, so API validation should reject excess scale if rounding is not intended. Altering a populated column can require a strong table lock and may rewrite data; test duration and lock impact against a representative database.

# Evidence

- Local configuration: `src/main/resources/application.yml` sets `spring.sql.init.mode: always`, loads `classpath:db/schema.sql` as the schema script, and sets Hibernate `ddl-auto: none`. Therefore Hibernate will not perform this conversion, while Spring SQL initialization runs on every application startup.
- Local DDL: `src/main/resources/db/schema.sql` creates tables with `IF NOT EXISTS`; `fact_planning.value`, `audit_log.old_value`, and `audit_log.new_value` are currently `INTEGER` there. The standalone schema script already declares these columns as `NUMERIC(18,4)`.
- Primary-source pages to verify before production rollout: PostgreSQL `ALTER TABLE` (`https://www.postgresql.org/docs/current/sql-altertable.html`) and numeric types (`https://www.postgresql.org/docs/current/datatype-numeric.html`). Web search/fetch was unavailable in this session, so those pages and exact target-version behavior were not independently checked.

# Working reference

NONE FOUND — unverified. No running PostgreSQL major-version implementation or tested migration reference was available in the workspace or tools exposed to this session. Do not claim production compatibility until this migration is executed in the target PostgreSQL version.

# Silent-failure modes

- Keeping Java `Integer` fields, DTOs, request validation, or integer aggregation after the DDL change still rejects or loses fractional values before/after persistence.
- A direct cast to `NUMERIC(18,4)` rounds values whose input scale exceeds four; it does not preserve arbitrary precision.
- A migration that only changes fresh-table DDL leaves existing `INTEGER` columns unchanged because `CREATE TABLE IF NOT EXISTS` does not alter an existing table.
- An unconditional or unguarded startup migration may repeatedly take locks; simultaneous application starts also need serialization or a deployment migration gate.
- Ignoring unexpected catalog types can hide schema drift. The candidate migration instead fails for types other than `INTEGER` or exact `NUMERIC(18,4)`.
- If the Spring SQL script parser does not accept the PostgreSQL dollar-quoted `DO` block, initialization will fail. Verify parser behavior before wiring this body into `schema-locations`; otherwise execute it as a pre-start deployment migration.

# Full component set

- Database: `src/main/resources/db/schema.sql`; `new schema and insert scrips/vecv_sop_schema_identity_mandatory_only.sql`; the Spring startup configuration in `src/main/resources/application.yml`.
- Seeds: `src/main/resources/db/seed-workflow.sql` contains `fact_planning` inserts; check every configured seed script for decimal literals and add a fractional fixture. The standalone schema package should also be checked for any accompanying insert scripts.
- Java/API path: `FactPlanning`; `IndentDtos` and `CycleDtos`; `IndentCommandService`; `IndentReadService`; controllers and tests that serialize or accept fact values. No Java `audit_log` entity was found in the inspected source paths; search the full repository before implementation.

# Chosen approach & Rejected alternatives

Use a forward-only, guarded PostgreSQL migration after the relevant tables exist. On each run, convert only an `INTEGER` column, skip exact `NUMERIC(18,4)`, and stop on missing or unexpected schema. Keep fresh-install DDL at `NUMERIC(18,4)`. Preserve the existing startup ordering only after confirming the Spring SQL parser accepts the `DO` body and startup migrations are serialized; otherwise run the guarded script as a deployment pre-start step. Back up and test existing data before rollout.

Rejected: relying only on `CREATE TABLE IF NOT EXISTS` (does not upgrade existing columns); unguarded repeated `ALTER COLUMN TYPE` statements (unnecessary startup locking); silent casts from arbitrary unexpected types; and adding Flyway/Liquibase without checking project dependency policy and operating requirements.

# Impact on decision

This is sufficient to scope TASK-001 and document a candidate migration, but not to assert a verified startup integration. Before marking the task ready, verify PostgreSQL behavior on the deployed major, Spring's script handling of dollar-quoted blocks, startup concurrency/locking, and an existing-database upgrade with representative rows. Keep the implementation blocked on those checks or choose the explicit pre-start migration path.
