package com.vecv.snop.domain;

import com.vecv.snop.domain.enums.RunFlow;
import com.vecv.snop.domain.enums.RunStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "workflow_run")
public class WorkflowRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "workflow_run_id", length = 200)
    private String workflowRunId;

    @Column(name = "tenant", length = 200)
    private String tenant;

    @Column(name = "cycle_type", length = 200)
    private String cycleType;

    @Column(name = "cycle_flow", length = 200)
    private String cycleFlow;

    @Column(name = "workflow", length = 200)
    private String workflow;

    @Column(name = "workflow_version", length = 200)
    private String workflowVersion;

    @Column(name = "parent_run", length = 200)
    private String parentRun;

    @Enumerated(EnumType.STRING)
    @Column(name = "flow", nullable = false, length = 32)
    private RunFlow flow;

    @Column(name = "base_period", length = 200)
    private String basePeriod;

    @Column(name = "planning_horizon", length = 200)
    private String planningHorizon;

    @Column(name = "scenario", length = 200)
    private String scenario;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private RunStatus status;

    @Column(name = "started_by", length = 200)
    private String startedBy;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    public String getWorkflowRunId() {
        return workflowRunId;
    }

    public void setWorkflowRunId(String workflowRunId) {
        this.workflowRunId = workflowRunId;
    }

    public String getTenant() {
        return tenant;
    }

    public void setTenant(String tenant) {
        this.tenant = tenant;
    }

    public String getCycleType() {
        return cycleType;
    }

    public void setCycleType(String cycleType) {
        this.cycleType = cycleType;
    }

    public String getCycleFlow() {
        return cycleFlow;
    }

    public void setCycleFlow(String cycleFlow) {
        this.cycleFlow = cycleFlow;
    }

    public String getWorkflow() {
        return workflow;
    }

    public void setWorkflow(String workflow) {
        this.workflow = workflow;
    }

    public String getWorkflowVersion() {
        return workflowVersion;
    }

    public void setWorkflowVersion(String workflowVersion) {
        this.workflowVersion = workflowVersion;
    }

    public String getParentRun() {
        return parentRun;
    }

    public void setParentRun(String parentRun) {
        this.parentRun = parentRun;
    }

    public RunFlow getFlow() {
        return flow;
    }

    public void setFlow(RunFlow flow) {
        this.flow = flow;
    }

    public String getBasePeriod() {
        return basePeriod;
    }

    public void setBasePeriod(String basePeriod) {
        this.basePeriod = basePeriod;
    }

    public String getPlanningHorizon() {
        return planningHorizon;
    }

    public void setPlanningHorizon(String planningHorizon) {
        this.planningHorizon = planningHorizon;
    }

    public String getScenario() {
        return scenario;
    }

    public void setScenario(String scenario) {
        this.scenario = scenario;
    }

    public RunStatus getStatus() {
        return status;
    }

    public void setStatus(RunStatus status) {
        this.status = status;
    }

    public String getStartedBy() {
        return startedBy;
    }

    public void setStartedBy(String startedBy) {
        this.startedBy = startedBy;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
