# Integrations — vecv-snop-api

## Summary

**This service has no runtime integrations with external systems.** It is a self-contained REST + PostgreSQL application:

- ❌ No Feign/OpenFeign clients, no `RestClient`/`WebClient` calls
- ❌ No Kafka/RabbitMQ/JMS
- ❌ No AWS/Azure/GCP SDKs
- ❌ No email/SMTP, no SMS/push
- ❌ No caching (Redis/Ehcache) or external feature flags
- ❌ No BPMN engine (Flowable/Camunda) calls

All "integration-like" behavior is achieved through **pre-loaded database content** (seed/ETL) and **JWT identity** provided by an upstream IdP that shares the symmetric secret.

---

## Inbound integration points

### 1. REST API consumers
- **Direction:** inbound (clients call this API).
- **Consumers (expected):** dealer-facing web frontend (S&OP UI), Postman collection (`VECVplan_Dealer_Indent_Postman_Collection.json`), curl scripts.
- **Contract:** JSON over HTTP, port 8080; see `ai-context/APIs.md`.
- **Auth:** Bearer JWT minted by an external issuer (shared HS256 secret with `app.auth.jwt-secret`).

### 2. Database-hosted reference data (ETL-by-SQL)
- **Direction:** inbound (data lands in PostgreSQL before/at app start).
- **Mechanism:** `spring.sql.init` applies `db/seed-data.sql` and `db/workbook-data.sql` at every startup; in production-like environments, upstream ETL is expected to load `fact_planning` reference rows (`workflow_run_id IS NULL`) from source systems.
- **Implied upstream sources** (documented in the `measure.source` column, not code):
  - SAP (dimension_member source_system = SAP)
  - ECC — offtake actuals (`HistoricalDemandActualRaw`)
  - DBM — retail actuals (`HistoricalDemandActualDBMRaw`)
  - OLAP stock feed — FinishedGoodsOnHand, StockAging*, LivePO, Pipeline* stages
  - Data science — StatisticalForecast
  - Finance — AnnualBusinessPlan; Market data — TotalIndustryVolume
- **Message/record shape:** rows in `fact_planning` (measure_id, period_id, dim1_product, dim2_market, value).

### 3. IdP / token issuer (implicit)
- An identity provider issues HS256 JWTs with the documented claims (`sub`, `name`, `dealer_member_id`, `roles`).
- The repo's `jwt-token.ps1` is a **dev-only stand-in** issuer.

---

## Outbound integration points

**None.** Submitting a dealer indent only updates `workflow_task` in the local DB. There is no notification to CSM, no event publication, no push to ERP.

---

## Future/latent integration surface (data model hints only — not implemented)

| Table / concept | Implied integration |
|---|---|
| `run_contribution` | Child-run → master-run consolidation (rush → monthly S&OP) — computation not implemented |
| `measure` DERIVED types (ROLLING_SUM/SHIFT/ADD/SUBTRACT/FROM_RUN) | A calculation engine that materializes derived measures — API computes trends in Java instead |
| `audit_log`, `reason_code` | Governance/audit trail writes on value changes — API does not write them |
| `app_user`, `role`, `user_role`, `role_permission` | External SSO sync + fine-grained RBAC enforcement — not consulted at runtime |
| Downstream steps (CSM/RSM/VH/ISO measures like `DomCsmIndent`) | Higher-rank review portals — no endpoints in this backend |
| `workflow_step.reference_measures` per step | Role-specific reference column sets — currently hardcoded in `IndentReadService` |

---

## Network/runtime footprint

- Listens: TCP 8080.
- Connects to: PostgreSQL at `${DB_HOST}:${DB_PORT}` (default 10.100.240.34:8000).
- No other egress.

## Notes for AI

- If asked to "add an integration," there is no existing client scaffolding to extend — introduce a WebClient/RestClient bean and config properties from scratch.
- Reference facts are the integration seam: replace/refresh `fact_planning` rows with `workflow_run_id IS NULL` to simulate any upstream feed without code changes.
- The single shared JWT secret means this API trusts any holder of the secret; integrating with a real IdP likely means moving to JWKS/RS256 (`JwtDecoders.fromIssuerLocation`).
