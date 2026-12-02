---
derives-from: [research/decimal-precision-migration]
date: 2026-10-29
status: accepted
---

# ADR: ASM/CSM Cluster Moderation

## Context

The backend currently exposes dealer-specific cycle, indent-line, and submission APIs. Dealer authorization is bound to the `dealer_member_id` JWT claim and must not be widened for an ASM/CSM user. The data model already has a domestic hierarchy of region, cluster, and dealer; CSM workflow step `DS-2`; cluster task `TK-CSM-N`; a CSM role; and `DomCsmIndent` as the cluster-written measure. The supplied ASM OpenAPI contract requires a CSM to review consolidated dealer demand and moderate it for one cluster and one product vertical.

A CSM user's existing identity anchor is the cluster (`D-CSM-N` for the seeded user). The product hierarchy maps each FERT to its vertical through the FERT member's parent. The pre-ASM schema already has `user_scope`, which can persist the explicit one-vertical assignment without a dedicated assignment table.

## Decision

Use existing `/login` and JWT implementation. For CSM users, mint server-derived claims from the existing cluster anchor and exactly one active product-vertical grant in `user_scope`. Preserve dealer claims and semantics. Add separate ASM authorization and cluster workflow resolution; do not change dealer authorization or dealer controllers.

Read consolidated values by summing `DomDealerIndent` facts across direct dealer children of the authorized cluster, scoped to FERTs that belong to the authorized vertical. Missing dealer values count as zero. The dealer aggregate is displayed for reference and is never changed by ASM edits. Store ASM-entered values separately as cluster-scoped `DomCsmIndent` facts. If no ASM fact exists, the displayed ASM value defaults to the dealer aggregate; clear removes the ASM fact and restores that displayed default. Persist exception reasons and ASM metadata only through a CSM-owned additive structure if a fact alone cannot represent the required state unambiguously.
Read `DomDealerIndent` across direct dealer children in the authorized cluster, scoped to FERTs in the assigned vertical; missing dealer facts count as zero. Keep this aggregate immutable. Store numeric overrides separately as cluster-scoped `DomCsmIndent` facts. One transactional JDBC state-store adapter appends reason/operation snapshots to existing `audit_log`, using the text fact reference field for a stable scope-hash key, `note` for JSON state, and `old_value`/`new_value` for aggregate totals; leave nullable FK IDs unset. Use the generated audit `id` as the monotonic line version/ETag, with `v0` before the first event. Under the existing run/task lock, compare the expected latest ID and append the next event. Clear removes override facts and appends a null-reason state.

CSM edits are non-negative whole units, use the current optimistic-version/ETag pattern, and are allowed only while the CSM cluster task and workflow run are open and before cutoff. CSM submit/reopen are manual lifecycle transitions on that cluster task. The CSM has no endpoint to create FERTs.

## Integration Contract

One authorization mechanism owns ASM scope: claims minted by `/login` from the cluster anchor and exactly one active product-vertical `user_scope`, then validated against active members. One context mechanism owns CSM task/cutoff resolution. One state-store mechanism owns reason/version snapshots in `audit_log`. One display rule uses a differing `DomCsmIndent` value when present and the dealer aggregate otherwise. Dealer APIs retain their existing `dealer_member_id` authorization. This design adds no tables, columns, or migration-created objects.

For TASK-002 development, deterministic test-only mock reference values are sufficient. Do not add fabricated average/ABP facts to startup seed scripts. Production average/ABP source integration is not a release gate for this task unless separately requested.

## Components

- Identity/configuration: `AppUser` anchor, role catalog, existing `user_scope`, `TokenService`, and `IdentityService`.
- Hierarchy/product scope: `DimensionMember` and its existing parent relationship from FERT to VERTICAL and dealer to CLUSTER.
- Workflow: `WorkflowTask`, `WorkflowRun`, time buckets, existing DS-2/cluster task data, and a CSM context resolver.
- Planning data: `FactPlanning`, additive repository queries, and an ASM read/command service that reuses dealer-level product/reference helpers where appropriate.
- Planning/state data: `FactPlanning` for numeric facts; `audit_log` for reason/version snapshots through one state-store adapter; ASM read/command service.
- HTTP/test surface: new ASM DTO/controller/service tests, plus dealer regression tests.

## Teardown

The implementation adds no DDL. Remove ASM-only table creation from fresh-schema scripts and retire the unexecuted V002 creator; never drop tables from databases where they may already exist. Leave already-created tables and their data untouched but unused. Retain `audit_log` history under existing retention rules, and do not alter user-managed datasource configuration.

## Verification Gate

Use only a disposable database initialized from the pre-ASM schema. Prove startup creates no ASM tables or columns; authenticate using a single CSM `user_scope`, then verify claims, aggregate scope, separate `DomCsmIndent` facts, `audit_log` reason/version state, clear semantics, stale ETags, reason gating, submit/reopen, unchanged dealer behavior, and cross-scope denial. Never use the datasource in user-edited `application.yml`.

## Consequences

The existing seeded CSM task becomes executable without changing dealer behavior. Assigning a CSM to a vertical is now an explicit data-management responsibility and must be seeded/migrated before an ASM account can receive a token. The broader supplied OpenAPI functions for SSO, logout, exports, saved views, and analytics are deliberately deferred until the moderation core is verified.
