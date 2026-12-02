# TASK-001 Verification

derives-from: TASK-001-decimal-precision
date: 2026-10-26

## GREEN

- Focused decimal tests passed: `mvn -q '-Dtest=DecimalFactValueTest,IndentLineDecimalApiTest' test`.
- Full Maven test suite passed: `mvn -q test`.
- Inspected `FactPlanning`: `value` is `BigDecimal`, mapped with precision 18 and scale 4; `version` remains `Integer`.
- Inspected the migration: it targets the three expected columns in schema `snop`, casts integer values to `NUMERIC(18,4)`, skips already-correct columns, and raises for missing columns or unexpected types.
- Applied the migration to the user-confirmed disposable `postgres_Temp` database, schema `snop`. All three columns were verified as `NUMERIC(18,4)`.
- Compared row IDs and values before and after: all 50 `fact_planning` rows were preserved exactly. `audit_log` was empty, so there were no pre-existing audit values to compare.
- Reran the migration successfully. Timings: lock acquisition 58 ms, first migration 131 ms, rerun 83 ms. The check used a 5-second lock timeout.
- With `audit_log` empty, transactionally simulated the old integer columns and inserted a synthetic row with values 12 and 345. The migration preserved both values and passed its rerun check; the test transaction was rolled back, leaving the audit table empty and the committed numeric schema intact.
- Started the Spring Boot app against the database on port 49283; startup completed and `/actuator/health` returned HTTP 200 with status `UP`. The temporary app process was stopped afterward.
- Added `FactPlanningDecimalPersistenceTest`; it saves `12.3456`, clears the JPA persistence context, reads the row from PostgreSQL, and verifies the exact value. The test targets only `SNOP_TEST_DATABASE_URL` values matching `snop_decimal_test_*` and was run against the dedicated test database.
- Added `IndentReadServiceDecimalAggregateTest`; two fact values (`12.3456` and `0.0001`) aggregate to `12.3457` through `CycleTotals`.
- Created the clean disposable database `snop_decimal_test_20261026`. Spring startup applied the fresh schema and seeds, the app health endpoint returned HTTP 200/`UP`, and the seeded `F-DECIMAL-PRECISION` value read back as `12.3456`.
- Focused decimal tests and the full Maven suite passed with the dedicated database variables set, so the JPA persistence test ran rather than being skipped.

## OPEN

- The migrated `postgres_Temp` database had no pre-existing audit rows; audit conversion/value preservation was validated with a synthetic integer fixture in a rolled-back transaction.

## SCRATCH-ONLY

- Maven output included JDK warnings about Mockito self-attaching a Java agent; tests completed successfully. These warnings do not affect migration verification.
- Initial smoke-test attempts on ports 8080 and 8081 found those ports occupied. The app was verified successfully on 49283; the existing listeners were not stopped or changed.