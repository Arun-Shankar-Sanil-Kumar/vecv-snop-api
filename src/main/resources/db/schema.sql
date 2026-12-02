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

CREATE SCHEMA IF NOT EXISTS snop;
SET search_path = snop, public;

/* =============================================================================
   1. TENANCY
   ============================================================================= */
CREATE TABLE IF NOT EXISTS tenant (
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
CREATE TABLE IF NOT EXISTS dimension (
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

CREATE TABLE IF NOT EXISTS dimension_level (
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

CREATE TABLE IF NOT EXISTS dimension_member (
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

CREATE INDEX IF NOT EXISTS ix_dimension_member_parent    ON dimension_member (parent_member_id);
CREATE INDEX IF NOT EXISTS ix_dimension_member_dimension ON dimension_member (dimension_id);
CREATE INDEX IF NOT EXISTS ix_dimension_member_level     ON dimension_member (level_id);
CREATE INDEX IF NOT EXISTS ix_dimension_member_source    ON dimension_member (source_system, source_code);
CREATE INDEX IF NOT EXISTS ix_dimension_member_active    ON dimension_member (dimension_id, is_active);


/* =============================================================================
   3. MEASURES & SCENARIOS
   ============================================================================= */
CREATE TABLE IF NOT EXISTS measure_operator (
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

CREATE TABLE IF NOT EXISTS measure (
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

CREATE TABLE IF NOT EXISTS measure_dimension (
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

CREATE TABLE IF NOT EXISTS scenario (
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
CREATE TABLE IF NOT EXISTS time_period (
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

CREATE INDEX IF NOT EXISTS ix_time_period_parent ON time_period (parent_period_id);
CREATE INDEX IF NOT EXISTS ix_time_period_grain  ON time_period (grain, start_date);

CREATE TABLE IF NOT EXISTS time_bucket (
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
CREATE TABLE IF NOT EXISTS planning_combination (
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
CREATE TABLE IF NOT EXISTS planning_horizon (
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

CREATE TABLE IF NOT EXISTS horizon_bucket (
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

CREATE TABLE IF NOT EXISTS workflow (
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

CREATE TABLE IF NOT EXISTS workflow_version (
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

CREATE TABLE IF NOT EXISTS workflow_step (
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

CREATE TABLE IF NOT EXISTS cycle_type (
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

CREATE TABLE IF NOT EXISTS cycle_flow (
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
CREATE TABLE IF NOT EXISTS workflow_run (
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
    version            INTEGER      NOT NULL DEFAULT 0,  -- JPA @Version, optimistic locking
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_workflow_run_run_id   UNIQUE (workflow_run_id),
    CONSTRAINT fk_workflow_run_parent   FOREIGN KEY (parent_run_id) REFERENCES workflow_run (id),
    CONSTRAINT ck_workflow_run_status   CHECK (status IN ('INITIALIZING','OPEN','CLOSED','CANCELLED'))
);

CREATE INDEX IF NOT EXISTS ix_workflow_run_parent ON workflow_run (parent_run_id);
CREATE INDEX IF NOT EXISTS ix_workflow_run_period ON workflow_run (base_period, status);

CREATE TABLE IF NOT EXISTS workflow_run_step (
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

CREATE TABLE IF NOT EXISTS workflow_task (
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
    version                 INTEGER      NOT NULL DEFAULT 0,  -- JPA @Version, optimistic locking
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

CREATE INDEX IF NOT EXISTS ix_workflow_task_owner ON workflow_task (owner_user_id, status);
CREATE INDEX IF NOT EXISTS ix_workflow_task_run   ON workflow_task (workflow_run_id, workflow_step_id);

CREATE TABLE IF NOT EXISTS run_contribution (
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
CREATE TABLE IF NOT EXISTS fact_planning (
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
    version             INTEGER      NOT NULL DEFAULT 0,  -- JPA @Version, optimistic locking
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_fact_planning_fact_id UNIQUE (fact_id),
    CONSTRAINT uk_fact_planning_cell    UNIQUE (workflow_run, scenario, measure, period,
                                                dim1_member, dim2_member, dim3_member, dim4_member,
                                                dim5_member, dim6_member, dim7_member, dim8_member)
);

CREATE INDEX IF NOT EXISTS ix_fact_planning_measure_period ON fact_planning (measure_ref_id, period_id);
CREATE INDEX IF NOT EXISTS ix_fact_planning_run            ON fact_planning (workflow_run_id);
CREATE INDEX IF NOT EXISTS ix_fact_planning_dim1           ON fact_planning (dim1_member_id);
CREATE INDEX IF NOT EXISTS ix_fact_planning_dim2           ON fact_planning (dim2_member_id);
CREATE INDEX IF NOT EXISTS ix_fact_planning_scenario       ON fact_planning (scenario_id, measure_ref_id, period_id);


/* =============================================================================
   9. ACCESS & SCOPING
   ============================================================================= */
CREATE TABLE IF NOT EXISTS app_user (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id             VARCHAR(100)    NOT NULL,           -- 'U-D05'
    tenant_ref_id       BIGINT,
    tenant              VARCHAR(100),
    external_id         VARCHAR(200)    NOT NULL,           -- SSO claim
    display_name        VARCHAR(200)    NOT NULL,
    anchor_member_id    BIGINT,
    anchor_member       VARCHAR(100),                       -- 'D-DLR-SHARMA'
    is_active           BOOLEAN         NOT NULL DEFAULT TRUE,
    password_hash       VARCHAR(100),  -- BCrypt; local/demo login only
    created_by          VARCHAR(100)    NOT NULL DEFAULT 'SYSTEM',
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_app_user_user_id      UNIQUE (user_id),
    CONSTRAINT uk_app_user_external_id  UNIQUE (external_id)
);

CREATE TABLE IF NOT EXISTS app_role (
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

CREATE TABLE IF NOT EXISTS user_role (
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

CREATE TABLE IF NOT EXISTS role_permission (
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

CREATE TABLE IF NOT EXISTS user_scope (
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
CREATE TABLE IF NOT EXISTS load_batch (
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

CREATE TABLE IF NOT EXISTS data_reconciliation (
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

CREATE INDEX IF NOT EXISTS ix_data_reconciliation_batch ON data_reconciliation (batch_ref_id);

/* =============================================================================
   11. GOVERNANCE / AUDIT
   ============================================================================= */
CREATE TABLE IF NOT EXISTS reason_code (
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

CREATE TABLE IF NOT EXISTS audit_log (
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

CREATE INDEX IF NOT EXISTS ix_audit_log_fact ON audit_log (fact_planning_id, created_at);
CREATE INDEX IF NOT EXISTS ix_audit_log_user ON audit_log (app_user_id, created_at);


/* =============================================================================
   12. FOREIGN KEYS  (numeric id -> id ; added last to allow any load order)
   Applied idempotently: a constraint is only added when pg_constraint has no
   entry with that name for the table, so restarts are no-ops.
   ============================================================================= */
