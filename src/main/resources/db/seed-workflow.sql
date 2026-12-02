/* =============================================================================
   VECV S&OP PLATFORM - RUNTIME / WORKFLOW SEED
   -----------------------------------------------------------------------------
   seed-data.sql loads master data only (products, measures, scenarios, periods,
   horizons, workflows, cycle config). It contains NO dealer members and NO
   runtime rows. This file adds the two missing groups:

     1. MARKET / DEALER HIERARCHY  (dimension_member under MARKET_DOMESTIC)
        Region -> Cluster -> Dealer. `code` is the level code ('REGION',
        'CLUSTER', 'DEALER'), matching dimension_level.code.

     2. RUNTIME                    workflow_step, workflow_run, time_bucket,
        planning_combination, workflow_task, fact_planning, app_user, user_role.

   ID conventions used by the API (keep them stable):
     dealers   D-DLR-<NAME>       cycles  RUN-<MON>-<FLOW>
     tasks     TK-D-<NAME>        steps   DS-1..DS-4
     FERT ids  P-FERT-<SAPCODE>   (taken from the seeded catalogue)

   Idempotent: every INSERT carries ON CONFLICT DO NOTHING. Numeric foreign keys
   are populated at the end by snop.resolve_fk() from the text business codes,
   exactly like the master seed.
   ============================================================================= */

SET search_path = snop, public;


/* -----------------------------------------------------------------------------
   1. MARKET HIERARCHY
   -------------------------------------------------------------------------- */

INSERT INTO snop.dimension_member
    (member_id, source_system, source_code, code, dimension, level, parent, name,
     is_leaf, path, is_active, attributes, created_by)
VALUES
    ('D-REG-N',  'SAP', 'REG-N',  'NORTH',  'MARKET_DOMESTIC', 'REGION',  NULL,                  'North Region',       FALSE, 'D-REG-N',  TRUE, NULL, 'SEED'),
    ('D-REG-S',  'SAP', 'REG-S',  'SOUTH',  'MARKET_DOMESTIC', 'REGION',  NULL,                  'South Region',       FALSE, 'D-REG-S',  TRUE, NULL, 'SEED'),
    ('D-CSM-N',  'SAP', 'CSM-N',  'CSM-N',  'MARKET_DOMESTIC', 'CLUSTER', 'D-REG-N',             'North Cluster',      FALSE, 'D-REG-N|D-CSM-N',  TRUE, NULL, 'SEED'),
    ('D-CSM-S',  'SAP', 'CSM-S',  'CSM-S',  'MARKET_DOMESTIC', 'CLUSTER', 'D-REG-S',             'South Cluster',      FALSE, 'D-REG-S|D-CSM-S',  TRUE, NULL, 'SEED'),
    ('D-DLR-SHARMA', 'SAP', 'DLR-SHARMA', 'SHARMA', 'MARKET_DOMESTIC', 'DEALER', 'D-CSM-N',       'Sharma Motors',      TRUE,  'D-REG-N|D-CSM-N|D-DLR-SHARMA', TRUE, NULL, 'SEED'),
    ('D-DLR-KHANNA', 'SAP', 'DLR-KHANNA', 'KHANNA', 'MARKET_DOMESTIC', 'DEALER', 'D-CSM-N',       'Khanna Motors',      TRUE,  'D-REG-N|D-CSM-N|D-DLR-KHANNA', TRUE, NULL, 'SEED'),
    ('D-DLR-PUNE',   'SAP', 'DLR-PUNE',   'PUNE',   'MARKET_DOMESTIC', 'DEALER', 'D-CSM-S',       'Pune Motors',        TRUE,  'D-REG-S|D-CSM-S|D-DLR-PUNE',   TRUE, NULL, 'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   2. WORKFLOW STEPS  (the DS ladder - only DS-1 is exposed by the API)
   -------------------------------------------------------------------------- */

INSERT INTO snop.workflow_step
    (step_id, workflow_version, workflow, step_no, role, writes_measure,
     task_scope_dimension, task_scope_level, entry_dimension, entry_level,
     edit_down_to_level, drill_dimension, drill_to_level, reference_measures,
     cutoff_offset_days, created_by)
VALUES
    ('DS-1', 'WV-DOM-001', 'WF-DOMESTIC', 10, 'Dealer', 'DomDealerIndent',
     'MARKET_DOMESTIC', 'DEALER', 'MARKET_DOMESTIC', 'DEALER',
     NULL, 'MARKET_DOMESTIC', 'DEALER',
     '["OfftakeL12","AnnualBusinessPlan"]', 15, 'SEED'),
    ('DS-2', 'WV-DOM-001', 'WF-DOMESTIC', 20, 'CSM', 'DomCsmIndent',
     'MARKET_DOMESTIC', 'CSM', 'MARKET_DOMESTIC', 'DEALER',
     'DEALER', 'MARKET_DOMESTIC', 'RSM',
     '["DomDealerIndent","OfftakeL12"]', 18, 'SEED'),
    ('DS-3', 'WV-DOM-001', 'WF-DOMESTIC', 30, 'RSM', 'DomRsmIndent',
     'MARKET_DOMESTIC', 'RSM', 'MARKET_DOMESTIC', 'RSM',
     NULL, 'MARKET_DOMESTIC', 'RSM',
     '["DomCsmIndent","OfftakeL12"]', 20, 'SEED'),
    ('DS-4', 'WV-DOM-001', 'WF-DOMESTIC', 40, 'VH', 'DomVerticalIndent',
     'PRODUCT', 'VERTICAL', 'PRODUCT', 'FERT',
     NULL, 'MARKET_DOMESTIC', 'RSM',
     '["DomRsmIndent","OfftakeL12","AnnualBusinessPlan"]', 22, 'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   3. WORKFLOW RUNS  (Aug-2026 monthly cycle)
   -------------------------------------------------------------------------- */

INSERT INTO snop.workflow_run
    (workflow_run_id, tenant, cycle_type, cycle_flow, workflow, workflow_version,
     parent_run, flow, base_period, planning_horizon, scenario, status,
     started_by, started_at, created_by)
VALUES
    ('RUN-AUG-MASTER', 'VECV', 'CT-MONTHLY', NULL, 'WF-DOMESTIC', 'WV-DOM-001',
     NULL, 'MASTER', '2026-M08', 'PH-ROLL', 'SC-BASE', 'OPEN', 'SYSTEM', CURRENT_TIMESTAMP, 'SEED'),
    ('RUN-AUG-DOM',    'VECV', 'CT-MONTHLY', 'CF-01', 'WF-DOMESTIC', 'WV-DOM-001',
     'RUN-AUG-MASTER', 'DOMESTIC', '2026-M08', 'PH-ROLL', 'SC-BASE', 'OPEN', 'SYSTEM', CURRENT_TIMESTAMP, 'SEED'),
    ('RUN-AUG-COCO',   'VECV', 'CT-MONTHLY', 'CF-02', 'WF-COCO', 'WV-COCO-001',
     'RUN-AUG-MASTER', 'COCO', '2026-M08', 'PH-3MONTH', 'SC-BASE', 'OPEN', 'SYSTEM', CURRENT_TIMESTAMP, 'SEED'),
    ('RUN-AUG-IB',     'VECV', 'CT-MONTHLY', 'CF-03', 'WF-IB', 'WV-IB-001',
     'RUN-AUG-MASTER', 'IB', '2026-M08', 'PH-MONTHLY', 'SC-BASE', 'OPEN', 'SYSTEM', CURRENT_TIMESTAMP, 'SEED'),
    ('RUN-AUG-IS',     'VECV', 'CT-MONTHLY', 'CF-04', 'WF-IS', 'WV-IS-001',
     'RUN-AUG-MASTER', 'IS', '2026-M08', 'PH-MONTHLY', 'SC-BASE', 'OPEN', 'SYSTEM', CURRENT_TIMESTAMP, 'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   4. TIME BUCKETS  (horizon of RUN-AUG-DOM: 4 planning weeks + 2 months)
   -------------------------------------------------------------------------- */

INSERT INTO snop.time_bucket
    (time_bucket_id, workflow_run, period, sequence_no, is_editable, is_locked, created_by)
VALUES
    ('TBK-DOM-01', 'RUN-AUG-DOM', '2026-M08-PW1', 1, TRUE, FALSE, 'SEED'),
    ('TBK-DOM-02', 'RUN-AUG-DOM', '2026-M08-PW2', 2, TRUE, FALSE, 'SEED'),
    ('TBK-DOM-03', 'RUN-AUG-DOM', '2026-M08-PW3', 3, TRUE, FALSE, 'SEED'),
    ('TBK-DOM-04', 'RUN-AUG-DOM', '2026-M08-PW4', 4, TRUE, FALSE, 'SEED'),
    ('TBK-DOM-05', 'RUN-AUG-DOM', '2026-M09',    5, TRUE, FALSE, 'SEED'),
    ('TBK-DOM-06', 'RUN-AUG-DOM', '2026-M10',    6, TRUE, FALSE, 'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   5. PLANNING ELIGIBILITY  (which FERT products each dealer may plan)
   -------------------------------------------------------------------------- */

INSERT INTO snop.planning_combination
    (combo_id, tenant, dim1_member, dim2_dimension, dim2_member, status, note, created_by)
VALUES
    ('PC-D01', 'VECV', 'P-FERT-80601107', 'MARKET_DOMESTIC', 'D-DLR-SHARMA', 'ACTIVE',    'seed from history', 'SEED'),
    ('PC-D02', 'VECV', 'P-FERT-80601246', 'MARKET_DOMESTIC', 'D-DLR-SHARMA', 'ACTIVE',    'seed from history', 'SEED'),
    ('PC-D03', 'VECV', 'P-FERT-80307014', 'MARKET_DOMESTIC', 'D-DLR-SHARMA', 'PROPOSED',  'dealer added mid-cycle - awaiting CSM ok', 'SEED'),
    ('PC-D04', 'VECV', 'P-FERT-80601107', 'MARKET_DOMESTIC', 'D-DLR-KHANNA', 'ACTIVE',    'seed from history', 'SEED'),
    ('PC-D05', 'VECV', 'P-FERT-80601246', 'MARKET_DOMESTIC', 'D-DLR-PUNE',   'ACTIVE',    'seed from history', 'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   6. DEALER TASKS  (cutoff far future so write paths are exercisable)
   -------------------------------------------------------------------------- */

INSERT INTO snop.workflow_task
    (task_id, workflow_run, workflow_step, task_scope_level, scope_dim1_member,
     status, cutoff_date, owner_user, created_by)
VALUES
    ('TK-D-SHARMA', 'RUN-AUG-DOM', 'DS-1', 'Dealer', 'D-DLR-SHARMA', 'OPEN', '2099-12-31', 'U-D-SHARMA', 'SEED'),
    ('TK-D-KHANNA', 'RUN-AUG-DOM', 'DS-1', 'Dealer', 'D-DLR-KHANNA', 'OPEN', '2099-12-31', 'U-D-KHANNA', 'SEED'),
    ('TK-D-PUNE',   'RUN-AUG-DOM', 'DS-1', 'Dealer', 'D-DLR-PUNE',   'OPEN', '2099-12-31', 'U-D-PUNE',   'SEED'),
    ('TK-CSM-N',    'RUN-AUG-DOM', 'DS-2', 'Cluster', 'D-CSM-N',     'OPEN', '2099-12-31', 'U-C-CSMN',   'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   7. REFERENCE FACTS  (workflow_run_id is NULL -> run-INDEPENDENT / run IS NULL)
   Measures: FinishedGoodsOnHand, StockAging*, LivePO, Pipeline*, Offtake, Retail
   -------------------------------------------------------------------------- */

INSERT INTO snop.fact_planning
    (fact_id, tenant, workflow_run, scenario, measure, period, dim1_member, dim2_member,
     value, created_by)
VALUES
    ('F-SH-FG-01',  'VECV', NULL, 'SC-BASE', 'FinishedGoodsOnHand', '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA', 25, 'SEED'),
    ('F-SH-FG-02',  'VECV', NULL, 'SC-BASE', 'FinishedGoodsOnHand', '2026-M08', 'P-FERT-80601246', 'D-DLR-SHARMA', 12, 'SEED'),
    ('F-SH-A60-01', 'VECV', NULL, 'SC-BASE', 'StockAgingLt60',      '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA', 14, 'SEED'),
    ('F-SH-A60-02', 'VECV', NULL, 'SC-BASE', 'StockAgingLt60',      '2026-M08', 'P-FERT-80601246', 'D-DLR-SHARMA',  7, 'SEED'),
    ('F-SH-A90-01', 'VECV', NULL, 'SC-BASE', 'StockAging60to90',   '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  6, 'SEED'),
    ('F-SH-A90-02', 'VECV', NULL, 'SC-BASE', 'StockAging60to90',   '2026-M08', 'P-FERT-80601246', 'D-DLR-SHARMA',  3, 'SEED'),
    ('F-SH-A18-01', 'VECV', NULL, 'SC-BASE', 'StockAging90to180',  '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  3, 'SEED'),
    ('F-SH-A18-02', 'VECV', NULL, 'SC-BASE', 'StockAging90to180',  '2026-M08', 'P-FERT-80601246', 'D-DLR-SHARMA',  1, 'SEED'),
    ('F-SH-AGT-01', 'VECV', NULL, 'SC-BASE', 'StockAgingGt180',    '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  2, 'SEED'),
    ('F-SH-AGT-02', 'VECV', NULL, 'SC-BASE', 'StockAgingGt180',    '2026-M08', 'P-FERT-80601246', 'D-DLR-SHARMA',  1, 'SEED'),
    ('F-SH-PO-01',  'VECV', NULL, 'SC-BASE', 'LivePO',              '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  4, 'SEED'),
    ('F-SH-PO-02',  'VECV', NULL, 'SC-BASE', 'LivePO',              '2026-M08', 'P-FERT-80601246', 'D-DLR-SHARMA',  2, 'SEED'),
    ('F-SH-PC-01',  'VECV', NULL, 'SC-BASE', 'PipelineConfirmed',   '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  3, 'SEED'),
    ('F-SH-FA-01',  'VECV', NULL, 'SC-BASE', 'FinanceAwaited',      '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  2, 'SEED'),
    ('F-SH-FC-01',  'VECV', NULL, 'SC-BASE', 'FinanceCleared',      '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  1, 'SEED'),
    ('F-SH-HI-01',  'VECV', NULL, 'SC-BASE', 'HotInquiry',          '2026-M08', 'P-FERT-80601107', 'D-DLR-SHARMA',  4, 'SEED'),
    ('F-KH-FG-01',  'VECV', NULL, 'SC-BASE', 'FinishedGoodsOnHand', '2026-M08', 'P-FERT-80601107', 'D-DLR-KHANNA', 18, 'SEED'),
    ('F-KH-PO-01',  'VECV', NULL, 'SC-BASE', 'LivePO',              '2026-M08', 'P-FERT-80601107', 'D-DLR-KHANNA',  6, 'SEED'),
    ('F-PN-FG-01',  'VECV', NULL, 'SC-BASE', 'FinishedGoodsOnHand', '2026-M08', 'P-FERT-80601246', 'D-DLR-PUNE',    9, 'SEED'),
    ('F-PN-PO-01',  'VECV', NULL, 'SC-BASE', 'LivePO',              '2026-M08', 'P-FERT-80601246', 'D-DLR-PUNE',    3, 'SEED')
ON CONFLICT DO NOTHING;

/* Offtake / Retail history - 12 prior periods per product, used by the L3/L6/L12
   and LYSM trend columns. window function keeps the statement readable. */
INSERT INTO snop.fact_planning
    (fact_id, tenant, workflow_run, scenario, measure, period, dim1_member, dim2_member,
     value, created_by)
SELECT 'F-TR-' || m.measure || '-' || p.product || '-' || t.period_id,
       'VECV', NULL, 'SC-BASE', m.measure, t.period_id, p.product, d.dealer,
       (5 + abs(hashtext(m.measure || p.product || t.period_id)) % 20), 'SEED'
FROM (VALUES ('Offtake'), ('Retail')) AS m(measure),
     (VALUES ('P-FERT-80601107'), ('P-FERT-80601246'), ('P-FERT-80307014')) AS p(product),
     (VALUES ('D-DLR-SHARMA'), ('D-DLR-KHANNA'), ('D-DLR-PUNE')) AS d(dealer),
     (SELECT period_id FROM snop.time_period
       WHERE grain = 'MONTH' AND period_id < '2026-M08'
       ORDER BY period_id DESC LIMIT 12) AS t
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   8. INDENT CELLS  (run-scoped: workflow_run = RUN-AUG-DOM, measure DomDealerIndent)
   Sharma starts with 5/4/6/5 for the four planning weeks; M09/M10 deliberately
   left empty so submit-preview reports LINES_WITHOUT_ENTRY in the demo.
   -------------------------------------------------------------------------- */

INSERT INTO snop.fact_planning
    (fact_id, tenant, workflow_run, scenario, measure, period, dim1_member, dim2_member,
     value, created_by)
VALUES
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601107::2026-M08-PW1', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW1', 'P-FERT-80601107', 'D-DLR-SHARMA', 5, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601107::2026-M08-PW2', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW2', 'P-FERT-80601107', 'D-DLR-SHARMA', 4, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601107::2026-M08-PW3', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW3', 'P-FERT-80601107', 'D-DLR-SHARMA', 6, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601107::2026-M08-PW4', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW4', 'P-FERT-80601107', 'D-DLR-SHARMA', 5, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601246::2026-M08-PW1', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW1', 'P-FERT-80601246', 'D-DLR-SHARMA', 2, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601246::2026-M08-PW2', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW2', 'P-FERT-80601246', 'D-DLR-SHARMA', 3, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601107::2026-M08-PW1', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW1', 'P-FERT-80307014', 'D-DLR-KHANNA', 3, 'SEED'),
    ('RUN-AUG-DOM::DomDealerIndent::P-FERT-80601246::2026-M08-PW1', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent', '2026-M08-PW1', 'P-FERT-80601246', 'D-DLR-PUNE',   2, 'SEED')
ON CONFLICT DO NOTHING;

INSERT INTO snop.fact_planning
    (fact_id, tenant, workflow_run, scenario, measure, period, dim1_member, dim2_member,
     value, created_by)
VALUES
    ('F-DECIMAL-PRECISION', 'VECV', 'RUN-AUG-DOM', 'SC-BASE', 'DomDealerIndent',
     '2026-M08-PW2', 'P-FERT-80601246', 'D-DLR-PUNE', 12.3456, 'SEED')
ON CONFLICT DO NOTHING;

/* -----------------------------------------------------------------------------
   9. DEMO USERS  (password_hash is backfilled by auth-seed.sql)
   anchor_member points straight at the dealer member id - the new schema has no
   free-text anchor_member_scope to parse.
   -------------------------------------------------------------------------- */

INSERT INTO snop.app_user
    (user_id, tenant, external_id, display_name, anchor_member, is_active, created_by)
VALUES
    ('U-D-SHARMA', 'VECV', 'sso-sharma', 'Sharma Dealer User', 'D-DLR-SHARMA', TRUE, 'SEED'),
    ('U-D-KHANNA', 'VECV', 'sso-khanna', 'Khanna Dealer User', 'D-DLR-KHANNA', TRUE, 'SEED'),
    ('U-D-PUNE',   'VECV', 'sso-pune',   'Pune Dealer User',   'D-DLR-PUNE',   TRUE, 'SEED'),
    ('U-C-CSMN',   'VECV', 'sso-csmn',   'North CSM',          'D-CSM-N',      TRUE, 'SEED'),
    ('U-ADM',      'VECV', 'sso-admin',  'Platform Admin',     NULL,           TRUE, 'SEED')
ON CONFLICT DO NOTHING;

INSERT INTO snop.user_scope
    (user_scope_id, tenant, app_user, app_role, workflow, dimension, dimension_member, is_active, created_by)
VALUES ('US-CSM-N-HD', 'VECV', 'U-C-CSMN', 'R-CSM', 'WF-DOMESTIC', 'PRODUCT', 'P-VERT-HD', TRUE, 'SEED')
ON CONFLICT DO NOTHING;

INSERT INTO snop.user_role (user_role_id, tenant, app_user, app_role, created_by)
VALUES
    ('UR-01', 'VECV', 'U-D-SHARMA', 'R-DLR', 'SEED'),
    ('UR-02', 'VECV', 'U-D-KHANNA', 'R-DLR', 'SEED'),
    ('UR-03', 'VECV', 'U-D-PUNE',   'R-DLR', 'SEED'),
    ('UR-04', 'VECV', 'U-C-CSMN',   'R-CSM', 'SEED'),
    ('UR-05', 'VECV', 'U-ADM',      'R-ADM', 'SEED')
ON CONFLICT DO NOTHING;

/*
   10. FK RESOLUTION
   The INSERTs above only ever carry the readable business code (e.g. 'parent',
   'workflow_run'); the numeric FKs are filled in here.
   The resolve_fk() function must be defined and executed separately if needed.
   -------------------------------------------------------------------------- */

























































/* Tenant backfill: every seeded row belongs to VECV. */
UPDATE snop.dimension            SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.measure              SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.scenario             SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.planning_horizon     SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.workflow             SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.cycle_type           SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.workflow_run         SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.planning_combination SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.fact_planning        SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.app_user             SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.app_role             SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;
UPDATE snop.user_role            SET tenant_ref_id = (SELECT id FROM snop.tenant WHERE code = 'VECV') WHERE tenant = 'VECV' AND tenant_ref_id IS NULL;