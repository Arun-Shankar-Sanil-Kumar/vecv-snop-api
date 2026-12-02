/* =============================================================================
   VECV S&OP PLATFORM - PHYSICAL DATA MODEL  (BIGINT IDENTITY STYLE)
   Source   : VECV_SOP_Master_Workbook_latest_from_Rohit.xlsx -> "Schema & Keys"
   Target   : PostgreSQL 13+   (no extension required, no uuid dependency)

   KEY PATTERN (per the agreed dimension_member structure)
   -------------------------------------------------------------------------
     id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY  -- surrogate
     <entity>_id     VARCHAR  UNIQUE                                  -- business key
                                                                         (member_id, measure_id, ...)
     <role>_id       BIGINT   -> FK to the parent table's numeric id
     <role>          VARCHAR  -> the SAME relationship as a readable business code

   Why both: INSERT scripts carry only the text code (parent, dimension, measure ...);
   the numeric FK is populated afterwards by section 14 (FK RESOLUTION). This is
   exactly how the dimension_member load works - the INSERT lists `parent`, never
   `parent_member_id`.

   Naming   : pk inline / uk_<table>_<cols> / fk_<table>_<role> / ck_<table>_<rule>
              ix_<table>_<cols>
   Audit    : created_by, created_at, updated_by, updated_at on EVERY table
   Excluded : tenant_dimension_slot (DEPRECATED - superseded by measure_dimension)
   ============================================================================= */

DROP SCHEMA IF EXISTS snop CASCADE;
CREATE SCHEMA snop;
SET search_path = snop, public;

CREATE OR REPLACE FUNCTION snop.fn_set_updated_at()
RETURNS trigger AS $$
BEGIN
    NEW.updated_at := CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;


/* =============================================================================
   1. TENANCY
   ============================================================================= */
CREATE TABLE tenant (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tenant_id           VARCHAR(100)    NOT NULL,           -- business key: 'T-VECV'
    code                VARCHAR(50)     NOT NULL,
    name                VARCHAR(200)    NOT NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'active',
    settings            JSONB,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_tenant_tenant_id  UNIQUE (tenant_id),
    CONSTRAINT uk_tenant_code       UNIQUE (code)
);


/* =============================================================================
   2. DIMENSIONS
   ============================================================================= */
CREATE TABLE dimension (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    dimension_id        VARCHAR(100)    NOT NULL,           -- 'DIM-PROD'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),                       -- 'VECV'
    code                VARCHAR(50)     NOT NULL,           -- 'PRODUCT' / 'MARKET_DOMESTIC'
    name                VARCHAR(200)    NOT NULL,
    description         VARCHAR(500),
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_dimension_dimension_id    UNIQUE (dimension_id),
    CONSTRAINT uk_dimension_code            UNIQUE (code)
);

CREATE TABLE dimension_level (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    level_id            VARCHAR(100)    NOT NULL,           -- 'LVL-FERT'
    dimension_id        BIGINT,
    dimension           VARCHAR(50)     NOT NULL,           -- 'PRODUCT'
    level_no            INTEGER         NOT NULL,           -- 10 / 20 / 30
    code                VARCHAR(50)     NOT NULL,           -- 'FERT'
    name                VARCHAR(200)    NOT NULL,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_dimension_level_level_id      UNIQUE (level_id),
    CONSTRAINT uk_dimension_level_dim_code      UNIQUE (dimension, code),
    CONSTRAINT ck_dimension_level_level_no      CHECK (level_no > 0)
);

CREATE TABLE dimension_member (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id           VARCHAR(100)    NOT NULL,           -- 'P-FERT-10159274'
    dimension_id        BIGINT,
    dimension           VARCHAR(50)     NOT NULL,
    level_id            BIGINT,
    level               VARCHAR(50)     NOT NULL,
    source_system       VARCHAR(50),
    source_code         VARCHAR(100),
    code                VARCHAR(100),
    parent_member_id    BIGINT,
    parent              VARCHAR(100),                       -- parent member business key
    name                VARCHAR(500),
    is_leaf             BOOLEAN         NOT NULL DEFAULT FALSE,
    effective_from      DATE,
    effective_to        DATE,
    path                VARCHAR(2000),
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    attributes          JSONB,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_dimension_member_member_id UNIQUE (member_id),
    CONSTRAINT fk_dimension_member_parent
        FOREIGN KEY (parent_member_id) REFERENCES dimension_member (id),
    CONSTRAINT ck_dimension_member_effective_dates
        CHECK (effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from)
);

CREATE INDEX ix_dimension_member_parent    ON dimension_member (parent_member_id);
CREATE INDEX ix_dimension_member_dimension ON dimension_member (dimension_id);
CREATE INDEX ix_dimension_member_level     ON dimension_member (level_id);
CREATE INDEX ix_dimension_member_source    ON dimension_member (source_system, source_code);
CREATE INDEX ix_dimension_member_active    ON dimension_member (dimension_id, is_active);


/* =============================================================================
   3. MEASURES & SCENARIOS
   ============================================================================= */
CREATE TABLE measure_operator (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    operator_code       VARCHAR(50)     NOT NULL,           -- 'ROLLING_SUM'
    input_count         INTEGER         NOT NULL,
    expected_params     VARCHAR(200),
    category            VARCHAR(50)     NOT NULL,
    description         VARCHAR(500),
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_measure_operator_code         UNIQUE (operator_code),
    CONSTRAINT ck_measure_operator_input_count  CHECK (input_count > 0)
);

CREATE TABLE measure (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    measure_id          VARCHAR(100)    NOT NULL,           -- 'M-DomDealerIndent'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    name                VARCHAR(100)    NOT NULL,           -- 'DomDealerIndent'
    display_label       VARCHAR(200)    NOT NULL,
    short_label         VARCHAR(50),
    unit                VARCHAR(20)     NOT NULL DEFAULT 'units',
    measure_type        VARCHAR(20)     NOT NULL,           -- STORED | DERIVED
    source              VARCHAR(300),
    operation           VARCHAR(50),                        -- -> measure_operator.operator_code
    inputs              JSONB,
    params              JSONB,
    default_aggregation VARCHAR(20)     NOT NULL DEFAULT 'SUM',
    time_aggregation    VARCHAR(20)     NOT NULL DEFAULT 'SUM',
    run_scope           VARCHAR(20)     NOT NULL,           -- INDEPENDENT | RUN_SCOPED
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_measure_measure_id        UNIQUE (measure_id),
    CONSTRAINT uk_measure_name              UNIQUE (name),
    CONSTRAINT ck_measure_type              CHECK (measure_type IN ('STORED','DERIVED')),
    CONSTRAINT ck_measure_run_scope         CHECK (run_scope IN ('INDEPENDENT','RUN_SCOPED')),
    CONSTRAINT ck_measure_default_agg       CHECK (default_aggregation IN ('SUM','AVG','MIN','MAX','LAST','WEIGHTED_AVG','RECOMPUTE')),
    CONSTRAINT ck_measure_time_agg          CHECK (time_aggregation    IN ('SUM','AVG','MIN','MAX','LAST','WEIGHTED_AVG','RECOMPUTE')),
    CONSTRAINT ck_measure_derived_needs_op  CHECK (measure_type <> 'DERIVED' OR operation IS NOT NULL)
);

CREATE TABLE measure_dimension (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    measure_ref_id      BIGINT,
    measure             VARCHAR(100)    NOT NULL,           -- 'DomDealerIndent'
    slot_no             INTEGER         NOT NULL,           -- 1 = PRODUCT, 2 = market
    dimension_id        BIGINT,
    dimension           VARCHAR(50)     NOT NULL,
    base_level_id       BIGINT,
    base_level          VARCHAR(50)     NOT NULL,           -- 'FERT' / 'Dealer'
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_measure_dimension_slot        UNIQUE (measure, slot_no),
    CONSTRAINT uk_measure_dimension_dim         UNIQUE (measure, dimension),
    CONSTRAINT ck_measure_dimension_slot_no     CHECK (slot_no BETWEEN 1 AND 8)
);

CREATE TABLE scenario (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    scenario_id         VARCHAR(100)    NOT NULL,           -- 'SC-BASE'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    code                VARCHAR(50)     NOT NULL,           -- 'BASELINE'
    name                VARCHAR(200)    NOT NULL,
    scenario_type       VARCHAR(20)     NOT NULL,           -- baseline | whatif | frozen
    is_locked           BOOLEAN         NOT NULL DEFAULT FALSE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_scenario_scenario_id  UNIQUE (scenario_id),
    CONSTRAINT uk_scenario_code         UNIQUE (code),
    CONSTRAINT ck_scenario_type         CHECK (scenario_type IN ('baseline','whatif','frozen'))
);


/* =============================================================================
   4. TIME
   ============================================================================= */
CREATE TABLE time_period (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    period_id           VARCHAR(30)     NOT NULL,           -- '2026-M08-PW1'
    grain               VARCHAR(20)     NOT NULL,           -- YEAR|QUARTER|MONTH|PLANNING_WEEK
    label               VARCHAR(50)     NOT NULL,
    start_date          DATE            NOT NULL,
    end_date            DATE            NOT NULL,
    parent_period_id    BIGINT,
    parent_period       VARCHAR(30),                        -- '2026-M08'
    sequence_in_parent  INTEGER,
    calendar_year       INTEGER,
    calendar_month      INTEGER,
    fiscal_year         VARCHAR(20),
    fiscal_quarter      INTEGER,
    fiscal_month_no     INTEGER,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_time_period_period_id UNIQUE (period_id),
    CONSTRAINT fk_time_period_parent    FOREIGN KEY (parent_period_id) REFERENCES time_period (id),
    CONSTRAINT ck_time_period_grain     CHECK (grain IN ('YEAR','QUARTER','MONTH','PLANNING_WEEK')),
    CONSTRAINT ck_time_period_dates     CHECK (end_date >= start_date),
    CONSTRAINT ck_time_period_cal_month CHECK (calendar_month IS NULL OR calendar_month BETWEEN 1 AND 12)
);

CREATE INDEX ix_time_period_parent ON time_period (parent_period_id);
CREATE INDEX ix_time_period_grain  ON time_period (grain, start_date);

CREATE TABLE time_bucket (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    time_bucket_id      VARCHAR(100)    NOT NULL,           -- 'TBK-01'
    workflow_run_id     BIGINT,
    workflow_run        VARCHAR(100)    NOT NULL,           -- 'RUN-AUG-DOM'
    period_id           BIGINT,
    period              VARCHAR(30)     NOT NULL,           -- '2026-M08-PW1'
    sequence_no         INTEGER         NOT NULL,
    is_editable         BOOLEAN         NOT NULL DEFAULT TRUE,
    is_locked           BOOLEAN         NOT NULL DEFAULT FALSE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_time_bucket_bucket_id     UNIQUE (time_bucket_id),
    CONSTRAINT uk_time_bucket_run_period    UNIQUE (workflow_run, period),
    CONSTRAINT uk_time_bucket_run_sequence  UNIQUE (workflow_run, sequence_no)
);


/* =============================================================================
   5. PLANNING ELIGIBILITY
   ============================================================================= */
CREATE TABLE planning_combination (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    combo_id            VARCHAR(100)    NOT NULL,           -- 'PC-01'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    dim1_member_id      BIGINT,
    dim1_member         VARCHAR(100)    NOT NULL,           -- 'P-FERT-TIP'
    dim2_dimension_id   BIGINT,
    dim2_dimension      VARCHAR(50)     NOT NULL,           -- 'MARKET_DOMESTIC'
    dim2_member_id      BIGINT,
    dim2_member         VARCHAR(100)    NOT NULL,           -- 'D-DLR-SHARMA'
    status              VARCHAR(20)     NOT NULL DEFAULT 'ACTIVE',
    note                VARCHAR(500),
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_planning_combination_combo_id UNIQUE (combo_id),
    CONSTRAINT uk_planning_combination_cell     UNIQUE (dim1_member, dim2_member),
    CONSTRAINT ck_planning_combination_status   CHECK (status IN ('ACTIVE','PROPOSED','INACTIVE'))
);


/* =============================================================================
   6. CYCLE / WORKFLOW CONFIGURATION (the recipe)
   ============================================================================= */
CREATE TABLE planning_horizon (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    planning_horizon_id VARCHAR(100)    NOT NULL,           -- 'PH-ROLL'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    code                VARCHAR(50)     NOT NULL,           -- 'ROLLING'
    name                VARCHAR(200)    NOT NULL,
    description         VARCHAR(500),
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_planning_horizon_horizon_id   UNIQUE (planning_horizon_id),
    CONSTRAINT uk_planning_horizon_code         UNIQUE (code)
);

CREATE TABLE horizon_bucket (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    horizon_bucket_id   VARCHAR(100)    NOT NULL,           -- 'HB-ROLL-1'
    planning_horizon_id BIGINT,
    planning_horizon    VARCHAR(100)    NOT NULL,           -- 'PH-ROLL'
    sequence_no         INTEGER         NOT NULL,
    offset_type         VARCHAR(30)     NOT NULL,           -- CURRENT_MONTH | MONTH_OFFSET
    offset_n            INTEGER         NOT NULL DEFAULT 0,
    grain               VARCHAR(20)     NOT NULL,
    note                VARCHAR(500),
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_horizon_bucket_bucket_id      UNIQUE (horizon_bucket_id),
    CONSTRAINT uk_horizon_bucket_horizon_seq    UNIQUE (planning_horizon, sequence_no),
    CONSTRAINT ck_horizon_bucket_offset_type    CHECK (offset_type IN ('CURRENT_MONTH','MONTH_OFFSET')),
    CONSTRAINT ck_horizon_bucket_grain          CHECK (grain IN ('YEAR','QUARTER','MONTH','PLANNING_WEEK'))
);

CREATE TABLE workflow (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workflow_id         VARCHAR(100)    NOT NULL,           -- 'WF-DOMESTIC'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    code                VARCHAR(50)     NOT NULL,           -- 'DOM_DEMAND'
    name                VARCHAR(200)    NOT NULL,
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_workflow_id  UNIQUE (workflow_id),
    CONSTRAINT uk_workflow_code         UNIQUE (code)
);

CREATE TABLE workflow_version (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workflow_version_id VARCHAR(100)    NOT NULL,           -- 'WV-DOM-001'
    workflow_ref_id     BIGINT,
    workflow            VARCHAR(100)    NOT NULL,           -- 'WF-DOMESTIC'
    version_no          INTEGER         NOT NULL,
    status              VARCHAR(20)     NOT NULL DEFAULT 'DRAFT',
    effective_from      DATE,
    effective_to        DATE,
    is_frozen           BOOLEAN         NOT NULL DEFAULT FALSE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_version_version_id   UNIQUE (workflow_version_id),
    CONSTRAINT uk_workflow_version_wf_version   UNIQUE (workflow, version_no),
    CONSTRAINT ck_workflow_version_status       CHECK (status IN ('DRAFT','ACTIVE','RETIRED')),
    CONSTRAINT ck_workflow_version_effective    CHECK (effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from)
);

CREATE TABLE workflow_step (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    step_id                 VARCHAR(100)    NOT NULL,       -- 'DS-1'
    workflow_version_id     BIGINT,
    workflow_version        VARCHAR(100)    NOT NULL,       -- 'WV-DOM-001'
    workflow                VARCHAR(100),                   -- 'WF-DOMESTIC' (denormalised for readability)
    step_no                 INTEGER         NOT NULL,
    role                    VARCHAR(100)    NOT NULL,       -- 'Dealer' / 'CSM' / 'RSM' / 'VH'
    writes_measure_id       BIGINT,
    writes_measure          VARCHAR(100)    NOT NULL,       -- 'DomDealerIndent'
    task_scope_dimension_id BIGINT,
    task_scope_dimension    VARCHAR(50)     NOT NULL,
    task_scope_level_id     BIGINT,
    task_scope_level        VARCHAR(50)     NOT NULL,
    entry_dimension_id      BIGINT,
    entry_dimension         VARCHAR(50)     NOT NULL,
    entry_level_id          BIGINT,
    entry_level             VARCHAR(50)     NOT NULL,
    edit_down_to_level_id   BIGINT,
    edit_down_to_level      VARCHAR(50),
    drill_dimension_id      BIGINT,
    drill_dimension         VARCHAR(50),
    drill_to_level_id       BIGINT,
    drill_to_level          VARCHAR(50),
    reference_measures      JSONB,
    cutoff_offset_days      INTEGER         NOT NULL DEFAULT 0,
    created_by              VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at              TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by              VARCHAR(100),
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_step_step_id         UNIQUE (step_id),
    CONSTRAINT uk_workflow_step_version_step    UNIQUE (workflow_version, step_no),
    CONSTRAINT ck_workflow_step_cutoff          CHECK (cutoff_offset_days >= 0)
);

CREATE TABLE cycle_type (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cycle_type_id               VARCHAR(100)    NOT NULL,   -- 'CT-MONTHLY'
    tenant_ref_id               BIGINT,
    tenant                      VARCHAR(100),
    code                        VARCHAR(50)     NOT NULL,   -- 'MONTHLY_SOP'
    name                        VARCHAR(200)    NOT NULL,
    cadence                     VARCHAR(30)     NOT NULL,
    default_planning_horizon_id BIGINT,
    default_planning_horizon    VARCHAR(100),               -- 'PH-ROLL'
    default_scenario_id         BIGINT,
    default_scenario            VARCHAR(100),               -- 'SC-BASE'
    consolidation_grain         VARCHAR(20),
    consolidated_measure_id     BIGINT,
    consolidated_measure        VARCHAR(100),               -- 'IsoConsolidatedIndent'
    base_period_offset          INTEGER         NOT NULL DEFAULT 0,
    is_active                   BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by                  VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at                  TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by                  VARCHAR(100),
    updated_at                  TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_cycle_type_cycle_type_id  UNIQUE (cycle_type_id),
    CONSTRAINT uk_cycle_type_code           UNIQUE (code),
    CONSTRAINT ck_cycle_type_cadence        CHECK (cadence IN ('monthly','weekly','fortnightly','quarterly','on_demand'))
);

CREATE TABLE cycle_flow (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cycle_flow_id       VARCHAR(100)    NOT NULL,           -- 'CF-01'
    cycle_type_id       BIGINT,
    cycle_type          VARCHAR(100)    NOT NULL,           -- 'CT-MONTHLY'
    child_workflow_id   BIGINT,
    child_workflow      VARCHAR(100)    NOT NULL,           -- 'WF-DOMESTIC'
    planning_horizon_id BIGINT,
    planning_horizon    VARCHAR(100),                       -- NULL = cycle default
    source_measure_id   BIGINT,
    source_measure      VARCHAR(100)    NOT NULL,           -- 'DomVerticalIndent'
    contribution_mode   VARCHAR(30)     NOT NULL DEFAULT 'ADD',
    sequence_no         INTEGER         NOT NULL DEFAULT 1,
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_cycle_flow_cycle_flow_id  UNIQUE (cycle_flow_id),
    CONSTRAINT uk_cycle_flow_cycle_workflow UNIQUE (cycle_type, child_workflow),
    CONSTRAINT ck_cycle_flow_contribution   CHECK (contribution_mode IN ('ADD','REALLOCATE','REPLACE','NET','REFERENCE_ONLY'))
);


/* =============================================================================
   7. RUNTIME (the execution)
   ============================================================================= */
CREATE TABLE workflow_run (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workflow_run_id     VARCHAR(100)    NOT NULL,           -- 'RUN-AUG-DOM'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    cycle_type_id       BIGINT,
    cycle_type          VARCHAR(100),
    cycle_flow_id       BIGINT,
    cycle_flow          VARCHAR(100),
    workflow_ref_id     BIGINT,
    workflow            VARCHAR(100),
    workflow_version_id BIGINT,
    workflow_version    VARCHAR(100),
    parent_run_id       BIGINT,
    parent_run          VARCHAR(100),                       -- 'RUN-AUG-MASTER'
    flow                VARCHAR(30)     NOT NULL,           -- MASTER/DOMESTIC/COCO/IB/IS/RUSH
    base_period_id      BIGINT,
    base_period         VARCHAR(30)     NOT NULL,           -- '2026-M08'
    planning_horizon_id BIGINT,
    planning_horizon    VARCHAR(100),
    scenario_id         BIGINT,
    scenario            VARCHAR(100)    NOT NULL,           -- 'SC-BASE'
    status              VARCHAR(20)     NOT NULL DEFAULT 'INITIALIZING',
    started_by          VARCHAR(100),
    started_at          TIMESTAMPTZ,
    completed_at        TIMESTAMPTZ,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_run_run_id   UNIQUE (workflow_run_id),
    CONSTRAINT fk_workflow_run_parent   FOREIGN KEY (parent_run_id) REFERENCES workflow_run (id),
    CONSTRAINT ck_workflow_run_status   CHECK (status IN ('INITIALIZING','OPEN','CLOSED','CANCELLED'))
);

CREATE INDEX ix_workflow_run_parent ON workflow_run (parent_run_id);
CREATE INDEX ix_workflow_run_period ON workflow_run (base_period, status);

CREATE TABLE workflow_run_step (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workflow_run_step_id    VARCHAR(100)    NOT NULL,       -- 'RS-AUG-DOM-DS1'
    workflow_run_id         BIGINT,
    workflow_run            VARCHAR(100)    NOT NULL,
    workflow_step_id        BIGINT,
    workflow_step           VARCHAR(100)    NOT NULL,       -- 'DS-1'
    status                  VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    opened_at               TIMESTAMPTZ,
    cutoff_date             DATE,
    closed_at               TIMESTAMPTZ,
    created_by              VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at              TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by              VARCHAR(100),
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_run_step_id          UNIQUE (workflow_run_step_id),
    CONSTRAINT uk_workflow_run_step_run_step    UNIQUE (workflow_run, workflow_step),
    CONSTRAINT ck_workflow_run_step_status      CHECK (status IN ('PENDING','OPENED','CUTOFF','CLOSED'))
);

CREATE TABLE workflow_task (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    task_id                 VARCHAR(100)    NOT NULL,       -- 'TK-D-SHARMA'
    workflow_run_id         BIGINT,
    workflow_run            VARCHAR(100)    NOT NULL,       -- 'RUN-AUG-DOM'
    workflow_step_id        BIGINT,
    workflow_step           VARCHAR(100)    NOT NULL,       -- 'DS-1'
    task_scope_level_id     BIGINT,
    task_scope_level        VARCHAR(50)     NOT NULL,       -- 'Dealer'
    scope_dim1_member_id    BIGINT,
    scope_dim1_member       VARCHAR(100),
    scope_dim2_member_id    BIGINT,
    scope_dim2_member       VARCHAR(100),
    scope_dim3_member_id    BIGINT,
    scope_dim3_member       VARCHAR(100),
    scope_dim4_member_id    BIGINT,
    scope_dim4_member       VARCHAR(100),
    owner_user_id           BIGINT,
    owner_user              VARCHAR(100),                   -- 'U-D-GG'
    status                  VARCHAR(20)     NOT NULL DEFAULT 'OPEN',
    cutoff_date             DATE,
    submitted_at            TIMESTAMPTZ,
    created_by              VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at              TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by              VARCHAR(100),
    updated_at              TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_task_task_id UNIQUE (task_id),
    CONSTRAINT uk_workflow_task_scope   UNIQUE (workflow_run, workflow_step,
                                                scope_dim1_member, scope_dim2_member,
                                                scope_dim3_member, scope_dim4_member),
    CONSTRAINT ck_workflow_task_status  CHECK (status IN ('OPEN','SUBMITTED','EXPIRED','FROZEN','REOPENED','CANCELLED'))
);

CREATE INDEX ix_workflow_task_owner ON workflow_task (owner_user_id, status);
CREATE INDEX ix_workflow_task_run   ON workflow_task (workflow_run_id, workflow_step_id);

CREATE TABLE run_contribution (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contribution_id     VARCHAR(100)    NOT NULL,           -- 'RC-01'
    source_run_id       BIGINT,
    source_run          VARCHAR(100)    NOT NULL,           -- 'RUN-RUSH-817'
    target_run_id       BIGINT,
    target_run          VARCHAR(100)    NOT NULL,           -- 'RUN-AUG-MASTER'
    source_measure_id   BIGINT,
    source_measure      VARCHAR(100)    NOT NULL,           -- 'RushApprovedQty'
    contribution_mode   VARCHAR(30)     NOT NULL DEFAULT 'ADD',
    contribution_factor NUMERIC(9,4)    NOT NULL DEFAULT 1,
    effective_period_id BIGINT,
    effective_period    VARCHAR(30)     NOT NULL,           -- '2026-M08'
    status              VARCHAR(20)     NOT NULL DEFAULT 'PROPOSED',
    approved_by         VARCHAR(100),
    approved_at         TIMESTAMPTZ,
    cancelled_by        VARCHAR(100),
    cancelled_at        TIMESTAMPTZ,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_run_contribution_contribution_id  UNIQUE (contribution_id),
    CONSTRAINT uk_run_contribution_src_tgt          UNIQUE (source_run, target_run, source_measure, effective_period),
    CONSTRAINT ck_run_contribution_mode             CHECK (contribution_mode IN ('ADD','REALLOCATE','REPLACE','NET','REFERENCE_ONLY')),
    CONSTRAINT ck_run_contribution_status           CHECK (status IN ('PROPOSED','APPROVED','REJECTED','CANCELLED')),
    CONSTRAINT ck_run_contribution_no_self_link     CHECK (source_run <> target_run)
);


/* =============================================================================
   8. THE CUBE
   ============================================================================= */
CREATE TABLE fact_planning (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fact_id             VARCHAR(100)    NOT NULL,           -- 'F-0001'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    workflow_run_id     BIGINT,
    workflow_run        VARCHAR(100),                       -- NULL when measure is run-INDEPENDENT
    scenario_id         BIGINT,
    scenario            VARCHAR(100)    NOT NULL,           -- 'SC-BASE'
    measure_ref_id      BIGINT,
    measure             VARCHAR(100)    NOT NULL,           -- 'DomDealerIndent'
    period_id           BIGINT,
    period              VARCHAR(30)     NOT NULL,           -- '2026-M08-PW1'
    dim1_member_id      BIGINT,
    dim1_member         VARCHAR(100),                       -- PRODUCT
    dim2_member_id      BIGINT,
    dim2_member         VARCHAR(100),                       -- the market
    dim3_member_id      BIGINT,
    dim3_member         VARCHAR(100),
    dim4_member_id      BIGINT,
    dim4_member         VARCHAR(100),
    dim5_member_id      BIGINT,
    dim5_member         VARCHAR(100),
    dim6_member_id      BIGINT,
    dim6_member         VARCHAR(100),
    dim7_member_id      BIGINT,
    dim7_member         VARCHAR(100),
    dim8_member_id      BIGINT,
    dim8_member         VARCHAR(100),
    value               NUMERIC(18,4),
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_fact_planning_fact_id UNIQUE (fact_id),
    CONSTRAINT uk_fact_planning_cell    UNIQUE (workflow_run, scenario, measure, period,
                                                dim1_member, dim2_member, dim3_member, dim4_member,
                                                dim5_member, dim6_member, dim7_member, dim8_member)
);

CREATE INDEX ix_fact_planning_measure_period ON fact_planning (measure_ref_id, period_id);
CREATE INDEX ix_fact_planning_run            ON fact_planning (workflow_run_id);
CREATE INDEX ix_fact_planning_dim1           ON fact_planning (dim1_member_id);
CREATE INDEX ix_fact_planning_dim2           ON fact_planning (dim2_member_id);
CREATE INDEX ix_fact_planning_scenario       ON fact_planning (scenario_id, measure_ref_id, period_id);


/* =============================================================================
   9. ACCESS & SCOPING
   ============================================================================= */
CREATE TABLE app_user (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id             VARCHAR(100)    NOT NULL,           -- 'U-D05'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    external_id         VARCHAR(200)    NOT NULL,           -- SSO claim
    display_name        VARCHAR(200)    NOT NULL,
    anchor_member_id    BIGINT,
    anchor_member       VARCHAR(100),                       -- 'D-DLR-SHARMA'
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_user_user_id      UNIQUE (user_id),
    CONSTRAINT uk_app_user_external_id  UNIQUE (external_id)
);

CREATE TABLE app_role (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    role_id             VARCHAR(100)    NOT NULL,           -- 'R-DLR'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    code                VARCHAR(50)     NOT NULL,           -- 'DEALER'
    name                VARCHAR(200)    NOT NULL,
    description         VARCHAR(500),
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_role_role_id  UNIQUE (role_id),
    CONSTRAINT uk_app_role_code     UNIQUE (code)
);

CREATE TABLE user_role (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_role_id        VARCHAR(100)    NOT NULL,           -- 'UR-1'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    app_user_id         BIGINT,
    app_user            VARCHAR(100)    NOT NULL,           -- 'U-D05'
    app_role_id         BIGINT,
    app_role            VARCHAR(100)    NOT NULL,           -- 'R-DLR'
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_role_user_role_id    UNIQUE (user_role_id),
    CONSTRAINT uk_user_role_user_role       UNIQUE (app_user, app_role)
);

CREATE TABLE role_permission (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    perm_id             VARCHAR(100)    NOT NULL,           -- 'RP-01'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    app_role_id         BIGINT,
    app_role            VARCHAR(100)    NOT NULL,           -- 'R-DLR'
    action              VARCHAR(20)     NOT NULL,           -- ENTER|VIEW|APPROVE|EXPORT|ADMIN
    measure_ref_id      BIGINT,
    measure             VARCHAR(100),                       -- NULL = all measures
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_role_permission_perm_id       UNIQUE (perm_id),
    CONSTRAINT uk_role_permission_role_action   UNIQUE (app_role, action, measure),
    CONSTRAINT ck_role_permission_action        CHECK (action IN ('ENTER','VIEW','APPROVE','EXPORT','ADMIN'))
);

CREATE TABLE user_scope (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_scope_id       VARCHAR(100)    NOT NULL,           -- 'US-01'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    app_user_id         BIGINT,
    app_user            VARCHAR(100)    NOT NULL,
    app_role_id         BIGINT,
    app_role            VARCHAR(100)    NOT NULL,
    workflow_ref_id     BIGINT,
    workflow            VARCHAR(100),                       -- NULL = all workflows
    dimension_id        BIGINT,
    dimension           VARCHAR(50)     NOT NULL,
    dimension_member_id BIGINT,
    dimension_member    VARCHAR(100)    NOT NULL,           -- sees data at-or-below this node
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_scope_user_scope_id  UNIQUE (user_scope_id),
    CONSTRAINT uk_user_scope_grant          UNIQUE (app_user, app_role, workflow, dimension_member)
);


/* =============================================================================
   10. ETL LOAD TRACKING & RECONCILIATION
   ============================================================================= */
CREATE TABLE load_batch (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    batch_id            VARCHAR(100)    NOT NULL,
    source_system       VARCHAR(100),
    file_name           VARCHAR(500),
    received_at         TIMESTAMPTZ,
    started_at          TIMESTAMPTZ,
    completed_at        TIMESTAMPTZ,
    status              VARCHAR(20),
    total_records       BIGINT,
    inserted_records    BIGINT,
    updated_records     BIGINT,
    rejected_records    BIGINT,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_load_batch_batch_id UNIQUE (batch_id)
);

CREATE TABLE data_reconciliation (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reconciliation_id   VARCHAR(100)    NOT NULL,
    batch_ref_id        BIGINT,
    batch               VARCHAR(100)    NOT NULL,
    table_name          VARCHAR(200)    NOT NULL,
    source_count        BIGINT,
    target_count        BIGINT,
    variance_count      BIGINT,
    status              VARCHAR(20),
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_data_reconciliation_id UNIQUE (reconciliation_id)
);

CREATE INDEX ix_data_reconciliation_batch ON data_reconciliation (batch_ref_id);

/* =============================================================================
   11. GOVERNANCE / AUDIT
   ============================================================================= */
CREATE TABLE reason_code (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reason_code_id      VARCHAR(100)    NOT NULL,           -- 'RC-1'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    code                VARCHAR(50)     NOT NULL,           -- 'DEALER_OVERSTATED'
    label               VARCHAR(200)    NOT NULL,
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_reason_code_reason_code_id    UNIQUE (reason_code_id),
    CONSTRAINT uk_reason_code_code              UNIQUE (code)
);

CREATE TABLE audit_log (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    audit_id            VARCHAR(100)    NOT NULL,           -- 'AU-001'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    fact_planning_id    BIGINT,
    fact_planning       VARCHAR(100)    NOT NULL,           -- 'F-0301'
    workflow_run_id     BIGINT,
    workflow_run        VARCHAR(100),
    workflow_step_id    BIGINT,
    workflow_step       VARCHAR(100),
    app_user_id         BIGINT,
    app_user            VARCHAR(100),
    old_value           NUMERIC(18,4),
    new_value           NUMERIC(18,4),
    reason_code_id      BIGINT,
    reason_code         VARCHAR(100),                       -- mandatory for RSM/VH/ISO overrides
    note                VARCHAR(1000),
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_audit_log_audit_id UNIQUE (audit_id)
);

CREATE INDEX ix_audit_log_fact ON audit_log (fact_planning_id, created_at);
CREATE INDEX ix_audit_log_user ON audit_log (app_user_id, created_at);


/* =============================================================================
   12. FOREIGN KEYS  (numeric id -> id ; added last to allow any load order)
   ============================================================================= */
ALTER TABLE dimension
    ADD CONSTRAINT fk_dimension_tenant              FOREIGN KEY (tenant_ref_id)        REFERENCES tenant (id);

ALTER TABLE dimension_level
    ADD CONSTRAINT fk_dimension_level_dimension     FOREIGN KEY (dimension_id)         REFERENCES dimension (id);

ALTER TABLE dimension_member
    ADD CONSTRAINT fk_dimension_member_dimension    FOREIGN KEY (dimension_id)         REFERENCES dimension (id),
    ADD CONSTRAINT fk_dimension_member_level        FOREIGN KEY (level_id)             REFERENCES dimension_level (id);

ALTER TABLE measure
    ADD CONSTRAINT fk_measure_tenant                FOREIGN KEY (tenant_ref_id)        REFERENCES tenant (id);

ALTER TABLE measure_dimension
    ADD CONSTRAINT fk_measure_dimension_measure     FOREIGN KEY (measure_ref_id)       REFERENCES measure (id),
    ADD CONSTRAINT fk_measure_dimension_dimension   FOREIGN KEY (dimension_id)         REFERENCES dimension (id),
    ADD CONSTRAINT fk_measure_dimension_base_level  FOREIGN KEY (base_level_id)        REFERENCES dimension_level (id);

ALTER TABLE scenario
    ADD CONSTRAINT fk_scenario_tenant               FOREIGN KEY (tenant_ref_id)        REFERENCES tenant (id);

ALTER TABLE time_bucket
    ADD CONSTRAINT fk_time_bucket_run               FOREIGN KEY (workflow_run_id)      REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_time_bucket_period            FOREIGN KEY (period_id)            REFERENCES time_period (id);

ALTER TABLE planning_combination
    ADD CONSTRAINT fk_planning_combination_tenant       FOREIGN KEY (tenant_ref_id)     REFERENCES tenant (id),
    ADD CONSTRAINT fk_planning_combination_dim1_member  FOREIGN KEY (dim1_member_id)    REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_planning_combination_dim2_dim     FOREIGN KEY (dim2_dimension_id) REFERENCES dimension (id),
    ADD CONSTRAINT fk_planning_combination_dim2_member  FOREIGN KEY (dim2_member_id)    REFERENCES dimension_member (id);

ALTER TABLE planning_horizon
    ADD CONSTRAINT fk_planning_horizon_tenant       FOREIGN KEY (tenant_ref_id)        REFERENCES tenant (id);

ALTER TABLE horizon_bucket
    ADD CONSTRAINT fk_horizon_bucket_horizon        FOREIGN KEY (planning_horizon_id)  REFERENCES planning_horizon (id);

ALTER TABLE workflow
    ADD CONSTRAINT fk_workflow_tenant               FOREIGN KEY (tenant_ref_id)        REFERENCES tenant (id);

ALTER TABLE workflow_version
    ADD CONSTRAINT fk_workflow_version_workflow     FOREIGN KEY (workflow_ref_id)      REFERENCES workflow (id);

ALTER TABLE workflow_step
    ADD CONSTRAINT fk_workflow_step_version         FOREIGN KEY (workflow_version_id)     REFERENCES workflow_version (id),
    ADD CONSTRAINT fk_workflow_step_writes_measure  FOREIGN KEY (writes_measure_id)       REFERENCES measure (id),
    ADD CONSTRAINT fk_workflow_step_scope_dim       FOREIGN KEY (task_scope_dimension_id) REFERENCES dimension (id),
    ADD CONSTRAINT fk_workflow_step_scope_level     FOREIGN KEY (task_scope_level_id)     REFERENCES dimension_level (id),
    ADD CONSTRAINT fk_workflow_step_entry_dim       FOREIGN KEY (entry_dimension_id)      REFERENCES dimension (id),
    ADD CONSTRAINT fk_workflow_step_entry_level     FOREIGN KEY (entry_level_id)          REFERENCES dimension_level (id),
    ADD CONSTRAINT fk_workflow_step_edit_level      FOREIGN KEY (edit_down_to_level_id)   REFERENCES dimension_level (id),
    ADD CONSTRAINT fk_workflow_step_drill_dim       FOREIGN KEY (drill_dimension_id)      REFERENCES dimension (id),
    ADD CONSTRAINT fk_workflow_step_drill_level     FOREIGN KEY (drill_to_level_id)       REFERENCES dimension_level (id);

ALTER TABLE cycle_type
    ADD CONSTRAINT fk_cycle_type_tenant             FOREIGN KEY (tenant_ref_id)                REFERENCES tenant (id),
    ADD CONSTRAINT fk_cycle_type_default_horizon    FOREIGN KEY (default_planning_horizon_id)  REFERENCES planning_horizon (id),
    ADD CONSTRAINT fk_cycle_type_default_scenario   FOREIGN KEY (default_scenario_id)          REFERENCES scenario (id),
    ADD CONSTRAINT fk_cycle_type_consol_measure     FOREIGN KEY (consolidated_measure_id)      REFERENCES measure (id);

ALTER TABLE cycle_flow
    ADD CONSTRAINT fk_cycle_flow_cycle_type         FOREIGN KEY (cycle_type_id)        REFERENCES cycle_type (id),
    ADD CONSTRAINT fk_cycle_flow_child_workflow     FOREIGN KEY (child_workflow_id)    REFERENCES workflow (id),
    ADD CONSTRAINT fk_cycle_flow_horizon            FOREIGN KEY (planning_horizon_id)  REFERENCES planning_horizon (id),
    ADD CONSTRAINT fk_cycle_flow_source_measure     FOREIGN KEY (source_measure_id)    REFERENCES measure (id);

ALTER TABLE workflow_run
    ADD CONSTRAINT fk_workflow_run_tenant           FOREIGN KEY (tenant_ref_id)        REFERENCES tenant (id),
    ADD CONSTRAINT fk_workflow_run_cycle_type       FOREIGN KEY (cycle_type_id)        REFERENCES cycle_type (id),
    ADD CONSTRAINT fk_workflow_run_cycle_flow       FOREIGN KEY (cycle_flow_id)        REFERENCES cycle_flow (id),
    ADD CONSTRAINT fk_workflow_run_workflow         FOREIGN KEY (workflow_ref_id)      REFERENCES workflow (id),
    ADD CONSTRAINT fk_workflow_run_version          FOREIGN KEY (workflow_version_id)  REFERENCES workflow_version (id),
    ADD CONSTRAINT fk_workflow_run_base_period      FOREIGN KEY (base_period_id)       REFERENCES time_period (id),
    ADD CONSTRAINT fk_workflow_run_horizon          FOREIGN KEY (planning_horizon_id)  REFERENCES planning_horizon (id),
    ADD CONSTRAINT fk_workflow_run_scenario         FOREIGN KEY (scenario_id)          REFERENCES scenario (id);

ALTER TABLE workflow_run_step
    ADD CONSTRAINT fk_workflow_run_step_run         FOREIGN KEY (workflow_run_id)      REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_workflow_run_step_step        FOREIGN KEY (workflow_step_id)     REFERENCES workflow_step (id);

ALTER TABLE workflow_task
    ADD CONSTRAINT fk_workflow_task_run             FOREIGN KEY (workflow_run_id)      REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_workflow_task_step            FOREIGN KEY (workflow_step_id)     REFERENCES workflow_step (id),
    ADD CONSTRAINT fk_workflow_task_scope_level     FOREIGN KEY (task_scope_level_id)  REFERENCES dimension_level (id),
    ADD CONSTRAINT fk_workflow_task_scope_dim1      FOREIGN KEY (scope_dim1_member_id) REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_workflow_task_scope_dim2      FOREIGN KEY (scope_dim2_member_id) REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_workflow_task_scope_dim3      FOREIGN KEY (scope_dim3_member_id) REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_workflow_task_scope_dim4      FOREIGN KEY (scope_dim4_member_id) REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_workflow_task_owner           FOREIGN KEY (owner_user_id)        REFERENCES app_user (id);

ALTER TABLE run_contribution
    ADD CONSTRAINT fk_run_contribution_source_run       FOREIGN KEY (source_run_id)       REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_run_contribution_target_run       FOREIGN KEY (target_run_id)       REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_run_contribution_source_measure   FOREIGN KEY (source_measure_id)   REFERENCES measure (id),
    ADD CONSTRAINT fk_run_contribution_effective_period FOREIGN KEY (effective_period_id) REFERENCES time_period (id);

ALTER TABLE fact_planning
    ADD CONSTRAINT fk_fact_planning_tenant      FOREIGN KEY (tenant_ref_id)   REFERENCES tenant (id),
    ADD CONSTRAINT fk_fact_planning_run         FOREIGN KEY (workflow_run_id) REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_fact_planning_scenario    FOREIGN KEY (scenario_id)     REFERENCES scenario (id),
    ADD CONSTRAINT fk_fact_planning_measure     FOREIGN KEY (measure_ref_id)  REFERENCES measure (id),
    ADD CONSTRAINT fk_fact_planning_period      FOREIGN KEY (period_id)       REFERENCES time_period (id),
    ADD CONSTRAINT fk_fact_planning_dim1        FOREIGN KEY (dim1_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim2        FOREIGN KEY (dim2_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim3        FOREIGN KEY (dim3_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim4        FOREIGN KEY (dim4_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim5        FOREIGN KEY (dim5_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim6        FOREIGN KEY (dim6_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim7        FOREIGN KEY (dim7_member_id)  REFERENCES dimension_member (id),
    ADD CONSTRAINT fk_fact_planning_dim8        FOREIGN KEY (dim8_member_id)  REFERENCES dimension_member (id);

ALTER TABLE app_user
    ADD CONSTRAINT fk_app_user_tenant           FOREIGN KEY (tenant_ref_id)    REFERENCES tenant (id),
    ADD CONSTRAINT fk_app_user_anchor_member    FOREIGN KEY (anchor_member_id) REFERENCES dimension_member (id);

ALTER TABLE app_role
    ADD CONSTRAINT fk_app_role_tenant           FOREIGN KEY (tenant_ref_id)    REFERENCES tenant (id);

ALTER TABLE user_role
    ADD CONSTRAINT fk_user_role_tenant          FOREIGN KEY (tenant_ref_id)    REFERENCES tenant (id),
    ADD CONSTRAINT fk_user_role_app_user        FOREIGN KEY (app_user_id)      REFERENCES app_user (id),
    ADD CONSTRAINT fk_user_role_app_role        FOREIGN KEY (app_role_id)      REFERENCES app_role (id);

ALTER TABLE role_permission
    ADD CONSTRAINT fk_role_permission_tenant    FOREIGN KEY (tenant_ref_id)    REFERENCES tenant (id),
    ADD CONSTRAINT fk_role_permission_app_role  FOREIGN KEY (app_role_id)      REFERENCES app_role (id),
    ADD CONSTRAINT fk_role_permission_measure   FOREIGN KEY (measure_ref_id)   REFERENCES measure (id);

ALTER TABLE user_scope
    ADD CONSTRAINT fk_user_scope_tenant         FOREIGN KEY (tenant_ref_id)       REFERENCES tenant (id),
    ADD CONSTRAINT fk_user_scope_app_user       FOREIGN KEY (app_user_id)         REFERENCES app_user (id),
    ADD CONSTRAINT fk_user_scope_app_role       FOREIGN KEY (app_role_id)         REFERENCES app_role (id),
    ADD CONSTRAINT fk_user_scope_workflow       FOREIGN KEY (workflow_ref_id)     REFERENCES workflow (id),
    ADD CONSTRAINT fk_user_scope_dimension      FOREIGN KEY (dimension_id)        REFERENCES dimension (id),
    ADD CONSTRAINT fk_user_scope_member         FOREIGN KEY (dimension_member_id) REFERENCES dimension_member (id);

ALTER TABLE data_reconciliation
    ADD CONSTRAINT fk_data_reconciliation_batch
        FOREIGN KEY (batch_ref_id) REFERENCES load_batch (id);

ALTER TABLE reason_code
    ADD CONSTRAINT fk_reason_code_tenant        FOREIGN KEY (tenant_ref_id)    REFERENCES tenant (id);

ALTER TABLE audit_log
    ADD CONSTRAINT fk_audit_log_tenant          FOREIGN KEY (tenant_ref_id)    REFERENCES tenant (id),
    ADD CONSTRAINT fk_audit_log_fact            FOREIGN KEY (fact_planning_id) REFERENCES fact_planning (id),
    ADD CONSTRAINT fk_audit_log_run             FOREIGN KEY (workflow_run_id)  REFERENCES workflow_run (id),
    ADD CONSTRAINT fk_audit_log_step            FOREIGN KEY (workflow_step_id) REFERENCES workflow_step (id),
    ADD CONSTRAINT fk_audit_log_app_user        FOREIGN KEY (app_user_id)      REFERENCES app_user (id),
    ADD CONSTRAINT fk_audit_log_reason_code     FOREIGN KEY (reason_code_id)   REFERENCES reason_code (id);


/* =============================================================================
   13. updated_at TRIGGERS
   ============================================================================= */
DO $trg$
DECLARE
    t text;
BEGIN
    FOR t IN
        SELECT table_name FROM information_schema.tables
        WHERE table_schema = 'snop' AND table_type = 'BASE TABLE'
    LOOP
        EXECUTE format(
            'CREATE TRIGGER trg_%1$s_set_updated_at
             BEFORE UPDATE ON snop.%1$I
             FOR EACH ROW EXECUTE PROCEDURE snop.fn_set_updated_at();', t);
    END LOOP;
END $trg$;


/* =============================================================================
   14. FK RESOLUTION  -  run AFTER each INSERT batch
   Populates the numeric <role>_id from the text <role> business code, so the
   INSERT scripts only ever carry readable codes (exactly like the
   dimension_member load, which lists `parent` and never `parent_id`).
   ============================================================================= */
CREATE OR REPLACE FUNCTION snop.resolve_fk(
    p_table     text,   -- table being populated
    p_text_col  text,   -- the business-code column, e.g. 'parent'
    p_id_col    text,   -- the numeric FK column, e.g. 'parent_member_id'
    p_ref_table text,   -- the referenced table
    p_ref_key   text    -- the referenced business key, e.g. 'member_id'
) RETURNS bigint AS $fk$
DECLARE
    v_rows bigint;
BEGIN
    EXECUTE format(
        'UPDATE snop.%I t
            SET %I = r.id
           FROM snop.%I r
          WHERE r.%I = t.%I
            AND t.%I IS NOT NULL
            AND t.%I IS DISTINCT FROM r.id',
        p_table, p_id_col, p_ref_table, p_ref_key, p_text_col, p_text_col, p_id_col);
    GET DIAGNOSTICS v_rows = ROW_COUNT;
    RETURN v_rows;
END;
$fk$ LANGUAGE plpgsql;

COMMENT ON FUNCTION snop.resolve_fk(text,text,text,text,text) IS
    'Resolves a text business-code column into its numeric FK. Idempotent - safe to re-run.';

/* ---- run these in order after loading (each returns the row count updated) ----

-- self-referencing hierarchies first
SELECT snop.resolve_fk('dimension_member','parent','parent_member_id','dimension_member','member_id');
SELECT snop.resolve_fk('time_period','parent_period','parent_period_id','time_period','period_id');
SELECT snop.resolve_fk('workflow_run','parent_run','parent_run_id','workflow_run','workflow_run_id');

-- tenant
SELECT snop.resolve_fk('dimension','tenant','tenant_ref_id','tenant','code');
SELECT snop.resolve_fk('measure','tenant','tenant_ref_id','tenant','code');
SELECT snop.resolve_fk('scenario','tenant','tenant_ref_id','tenant','code');

-- dimensions & levels
SELECT snop.resolve_fk('dimension_level','dimension','dimension_id','dimension','code');
SELECT snop.resolve_fk('dimension_member','dimension','dimension_id','dimension','code');
SELECT snop.resolve_fk('dimension_member','level','level_id','dimension_level','code');
SELECT snop.resolve_fk('measure_dimension','measure','measure_ref_id','measure','name');
SELECT snop.resolve_fk('measure_dimension','dimension','dimension_id','dimension','code');
SELECT snop.resolve_fk('measure_dimension','base_level','base_level_id','dimension_level','code');

-- config
SELECT snop.resolve_fk('horizon_bucket','planning_horizon','planning_horizon_id','planning_horizon','planning_horizon_id');
SELECT snop.resolve_fk('workflow_version','workflow','workflow_ref_id','workflow','workflow_id');
SELECT snop.resolve_fk('workflow_step','workflow_version','workflow_version_id','workflow_version','workflow_version_id');
SELECT snop.resolve_fk('workflow_step','writes_measure','writes_measure_id','measure','name');
SELECT snop.resolve_fk('cycle_flow','cycle_type','cycle_type_id','cycle_type','cycle_type_id');
SELECT snop.resolve_fk('cycle_flow','child_workflow','child_workflow_id','workflow','workflow_id');
SELECT snop.resolve_fk('cycle_flow','source_measure','source_measure_id','measure','name');

-- runtime
SELECT snop.resolve_fk('workflow_run','base_period','base_period_id','time_period','period_id');
SELECT snop.resolve_fk('workflow_run','scenario','scenario_id','scenario','scenario_id');
SELECT snop.resolve_fk('time_bucket','workflow_run','workflow_run_id','workflow_run','workflow_run_id');
SELECT snop.resolve_fk('time_bucket','period','period_id','time_period','period_id');
SELECT snop.resolve_fk('workflow_task','workflow_run','workflow_run_id','workflow_run','workflow_run_id');
SELECT snop.resolve_fk('workflow_task','workflow_step','workflow_step_id','workflow_step','step_id');
SELECT snop.resolve_fk('workflow_task','scope_dim1_member','scope_dim1_member_id','dimension_member','member_id');
SELECT snop.resolve_fk('workflow_task','scope_dim2_member','scope_dim2_member_id','dimension_member','member_id');

-- cube
SELECT snop.resolve_fk('fact_planning','workflow_run','workflow_run_id','workflow_run','workflow_run_id');
SELECT snop.resolve_fk('fact_planning','scenario','scenario_id','scenario','scenario_id');
SELECT snop.resolve_fk('fact_planning','measure','measure_ref_id','measure','name');
SELECT snop.resolve_fk('fact_planning','period','period_id','time_period','period_id');
SELECT snop.resolve_fk('fact_planning','dim1_member','dim1_member_id','dimension_member','member_id');
SELECT snop.resolve_fk('fact_planning','dim2_member','dim2_member_id','dimension_member','member_id');

-- ETL metadata
SELECT snop.resolve_fk('data_reconciliation','batch','batch_ref_id','load_batch','batch_id');

-- access & governance
SELECT snop.resolve_fk('app_user','anchor_member','anchor_member_id','dimension_member','member_id');
SELECT snop.resolve_fk('user_role','app_user','app_user_id','app_user','user_id');
SELECT snop.resolve_fk('user_role','app_role','app_role_id','app_role','role_id');
SELECT snop.resolve_fk('role_permission','app_role','app_role_id','app_role','role_id');
SELECT snop.resolve_fk('role_permission','measure','measure_ref_id','measure','name');
SELECT snop.resolve_fk('audit_log','fact_planning','fact_planning_id','fact_planning','fact_id');
SELECT snop.resolve_fk('audit_log','reason_code','reason_code_id','reason_code','code');

-- orphan check: any text code that did not resolve
SELECT member_id, parent FROM snop.dimension_member WHERE parent IS NOT NULL AND parent_member_id IS NULL;
-------------------------------------------------------------------------------- */

/* ============================== END OF SCRIPT ============================== */
