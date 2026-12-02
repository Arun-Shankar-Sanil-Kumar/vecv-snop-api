-- =====================================================================
-- Governance workbook data, converted to the snop schema (BIGINT id style).
--
-- Changes vs the pre-migration file:
--   * tenant_dimension_slot  -> table deprecated in the new model, no longer seeded
--   * role                   -> renamed to app_role (roles themselves are seeded
--                               by seed-data.sql from the master workbook)
--   * app_user / user_role   -> now owned by seed-workflow.sql (the demo dealer
--                               users must exist before workflow_task.owner_user
--                               and user_role rows resolve)
--   * audit_log              -> dropped; the sample rows referenced facts
--                               (F-0301, F-0101, ...) that no longer exist
--   * role_permission.role   -> app_role; measure names aligned with the
--                               measure.name values seeded by seed-data.sql
-- =====================================================================

INSERT INTO snop.reason_code (reason_code_id, tenant, code, label, is_active) VALUES
  ('RC-1', 'VECV', 'DEALER_OVERSTATED',  'Dealer overstated vs trend',     TRUE),
  ('RC-2', 'VECV', 'CAPACITY_CONSTRAINT','Capacity constrained',           TRUE),
  ('RC-3', 'VECV', 'MARKET_SOFTENING',   'Market softening',               TRUE),
  ('RC-4', 'VECV', 'FESTIVE_UPTICK',     'Festive / seasonal uptick',      TRUE),
  ('RC-5', 'VECV', 'SUPPLY_NETTING',     'Netted against on-hand stock',   TRUE),
  ('RC-6', 'VECV', 'PRUDENT_MODERATION', 'Prudent moderation',             TRUE),
  ('RC-9', 'VECV', 'OTHER',              'Other (see note)',               TRUE),
  ('RC-UPLIFT', 'VECV', 'UPLIFT',        'Uplift vs base plan',            TRUE)
ON CONFLICT DO NOTHING;

INSERT INTO snop.role_permission (perm_id, tenant, app_role, action, measure) VALUES
  ('RP-01', 'VECV', 'R-DLR', 'ENTER',   'DomDealerIndent'),
  ('RP-02', 'VECV', 'R-DLR', 'VIEW',    'DomDealerIndent'),
  ('RP-03', 'VECV', 'R-CSM', 'VIEW',    'DomDealerIndent'),
  ('RP-04', 'VECV', 'R-CSM', 'ENTER',   'DomCsmIndent'),
  ('RP-05', 'VECV', 'R-RSM', 'VIEW',    'DomCsmIndent'),
  ('RP-06', 'VECV', 'R-RSM', 'ENTER',   'DomRsmIndent'),
  ('RP-07', 'VECV', 'R-VH',  'VIEW',    'DomRsmIndent'),
  ('RP-08', 'VECV', 'R-VH',  'ENTER',   'DomVerticalIndent'),
  ('RP-09', 'VECV', 'R-VH',  'APPROVE', NULL),
  ('RP-10', 'VECV', 'R-ISO', 'VIEW',    'DomVerticalIndent'),
  ('RP-11', 'VECV', 'R-ISO', 'ENTER',   'IsoConsolidatedIndent'),
  ('RP-12', 'VECV', 'R-PPC', 'VIEW',    'IsoConsolidatedIndent'),
  ('RP-13', 'VECV', 'R-PPC', 'ENTER',   'StatisticalForecast'),
  ('RP-14', 'VECV', 'R-ADM', 'ADMIN',   NULL)
ON CONFLICT DO NOTHING;
