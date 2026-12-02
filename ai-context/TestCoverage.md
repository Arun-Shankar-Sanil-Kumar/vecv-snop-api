# Test Coverage — vecv-snop-api

## Current state: NO TESTS PRESENT

- `src/test` **does not exist** in the repository (verified: directory missing).
- Despite this, `pom.xml` declares test dependencies: `spring-boot-starter-test` (JUnit 5, MockMvc, AssertJ, Mockito, spring-test) and `spring-security-test`.
- `README.md` references `src/test/DealerIndentApiTest.java` and claims "mvn test continues to verify the read-only / already-submitted behaviour" — **this file is not in the repo** (likely removed or never committed).
- `db/test-reset.sql` (DROP TABLE CASCADE for all 30 app tables) is prepared "applied via spring.sql.init.schema-locations in @SpringBootTest only" — infrastructure intent exists, but no `@SpringBootTest` uses it yet.
- Build currently compiles/packages without test execution (`target/classes` exists; no `test-classes` observed).

**Effective coverage: 0% of controllers, services, repositories, security, and error handling.**

---

## Test-related assets that DO exist

| Asset | Purpose |
|---|---|
| `pom.xml` test deps | Ready for JUnit5 + Spring Security Test |
| `db/test-reset.sql` | Clean-slate DDL for integration tests (drops app tables, spares foreign `act_*`/`flw_*` tables) |
| `db/dev-reopen-task.sql` + `application-dev.yml` | Manual/human test support: reopen tasks so write endpoints behave like a live cycle |
| `jwt-token.ps1` | Manual auth token minting for Postman/curl smoke tests |
| `POST /login` + `db/auth-seed.sql` | In-app token issuance with deterministic per-user demo credentials |
| `VECVplan_Dealer_Indent_Postman_Collection.json` | Manual API exploration (folders: Identity, Dealer indent, Submission; 10 requests covering every business endpoint including `GET .../indent-lines/fert-options`) |
| Seed data | Deterministic demo fixtures (RUN-AUG-DOM, TK-D-SHARMA, P-FERT-TIP, etc.) usable as integration-test fixtures |

---

## Critical untested areas (priority order)

### P0 — Business correctness & data safety
1. **`IndentCommandService.saveCell`** — create vs update paths, expectedVersion semantics (0 for create), version mismatch 409, deterministic factId, locked period 409, period-not-in-cycle 422.
2. **`SubmissionService.submit`** — all six conflict branches (task mismatch, version, already submitted, run closed, task locked, window closed) and happy path (task flips to SUBMITTED, submittedAt in Asia/Kolkata).
3. **`CycleContextService.resolve/requireWritable`** — dealer not found/inactive, cycle/task not found, writability matrix (run CLOSED, task SUBMITTED, task EXPIRED, past cutoff).
4. **`IdentityService.authorize`** — dealer match, admin bypass (null claim + ADMIN/SNOP_ADMIN), mismatch → 403 ERR_DEALER_SCOPE, admin WITH conflicting claim → 403.
5. **`TokenService.login`** — happy path (token has `exp-iat` = `token-ttl-minutes`×60, roles = role codes, `dealer_member_id` only for `LVL-DOM-DEAL` users), unified 401 ERR_INVALID_CREDENTIALS for unknown user / wrong password / inactive / null hash, 422 on blank fields, minted token accepted by the resource server.
6. **`IndentReadService.fertOptions`** — inactive members excluded; `canAdd:false` exactly for the dealer's ACTIVE combinations; a PROPOSED/RETIRED combination still reports `canAdd:true`; top-level `canAddFert` tracks `context.writable()`; `search` filtering; deterministic `fertCode` ordering; unknown dealer/cycle/task still 404s.

### P1 — Aggregation & presentation logic
7. **`IndentReadService.totals`** — weekly→month rollup, "(W1-W4)" labels, blankLines.
8. **`LoadedCycle.trend`** — L3/L6/L12 rolling sums, LYSM index-12 behavior, period ordering assumption (periodId desc).
9. **`IndentReadService.line`** — reference column assembly, pipeline suppression via collapsedGroups, wasValue sequence alignment vs previous run, cell editable flag matrix.
10. **`previousRun` selection** — same workflow, max base period strictly less than current.
11. **`toProductReference` parsing** — tonnage regex, fuel/application/AC detection, model derivation.

### P2 — API contract & concurrency
12. **Batch endpoint** — mixed valid/invalid cells → HTTP 207 + partial saves; rejected error codes.
13. **Idempotency** — addLine/submit replay same response on repeated key; different operations don't collide; blank key = no-op.
14. **Optimistic locking** — concurrent cell updates → 409 ERR_OPTIMISTIC_LOCK via GlobalExceptionHandler mapping.
15. **Validation** — 422 ERR_VALIDATION field errors for bad bodies; 400 ERR_BAD_PAGING for size>500.
16. **Security chain** — 401 ERR_UNAUTHENTICATED for missing/expired token; 403 ERR_FORBIDDEN body shape; actuator + `/login` permitAll.
17. **Error envelope** — X-Request-Id/X-Error-Code headers, non_null JSON, requestId in ApiError.

### P3 — Edge cases
18. Inactive dealer, missing task for cycle, PROPOSED combination not rendered as a line but still addable, add-line duplicate 409, FERT validation (non-FERT 422, inactive product 422), tenant inheritance for new combinations, search matching (code/name/memberId), sort options, includeReference=false path.

---

## Recommended test strategy (when implementing)

- **Integration tests (`@SpringBootTest` + MockMvc + real PostgreSQL test container or the QA DB):**
  - Configure `spring.sql.init.schema-locations: classpath:db/test-reset.sql,classpath:db/schema.sql` (+ seed) per the comment in `test-reset.sql`; run tests against a disposable DB.
  - Mint HS256 test tokens in-test (same algorithm as `jwt-token.ps1`) or use `spring-security-test`'s `jwt()` post-processor with a `MockJwtDecoder`.
  - Reuse seed fixtures: dealers `D-DLR-SHARMA`/`D-DLR-KHANNA`/`D-DLR-PUNE`, cycle `RUN-AUG-DOM`, task `TK-D-*`, product `P-FERT-TIP`.
  - Default profile tasks are OPEN with cutoff 2099-12-31 → write paths testable without the dev profile.
- **Unit tests:** pure logic (`trend`, `previousMonth`, `comparator`, `toProductReference`, `IdempotencyStore`, `endOfDay`) — no Spring context needed.
- **Concurrency test:** two threads saving the same cell with same expectedVersion → one succeeds, one 409.
- Run with `mvn test` (surefire is inherited from the Boot parent).

---

## Gaps in quality tooling

- No CI configuration observed in the backend folder.
- No test coverage reporting (Jacoco absent).
- No static analysis (SpotBugs/Checkstyle absent).
- No Flyway/Liquibase, so schema drift between `schema.sql` and entities would only surface at runtime — a schema-validation test (`@DataJpaTest` boot) would catch it.
