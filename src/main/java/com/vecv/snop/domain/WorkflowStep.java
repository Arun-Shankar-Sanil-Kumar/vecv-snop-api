package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "workflow_step")
public class WorkflowStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "step_id", length = 200)
    private String stepId;

    @Column(name = "workflow_version", length = 200)
    private String workflowVersion;

    @Column(name = "workflow", length = 200)
    private String workflow;

    @Column(name = "step_no")
    private Integer stepNo;

    @Column(name = "role", length = 200)
    private String role;

    @Column(name = "writes_measure", length = 200)
    private String writesMeasure;

    @Column(name = "task_scope_dimension", length = 200)
    private String taskScopeDimension;

    @Column(name = "task_scope_level", length = 200)
    private String taskScopeLevel;

    @Column(name = "entry_dimension", length = 200)
    private String entryDimension;

    @Column(name = "entry_level", length = 200)
    private String entryLevel;

    @Column(name = "edit_down_to_level", length = 200)
    private String editDownToLevel;

    @Column(name = "drill_dimension", length = 200)
    private String drillDimension;

    @Column(name = "drill_to_level", length = 200)
    private String drillToLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reference_measures", columnDefinition = "jsonb")
    private String referenceMeasures;

    @Column(name = "cutoff_offset_days")
    private Integer cutoffOffsetDays;

    public String getStepId() {
        return stepId;
    }

    public void setStepId(String stepId) {
        this.stepId = stepId;
    }

    public String getWorkflowVersion() {
        return workflowVersion;
    }

    public void setWorkflowVersion(String workflowVersion) {
        this.workflowVersion = workflowVersion;
    }

    public String getWorkflow() {
        return workflow;
    }

    public void setWorkflow(String workflow) {
        this.workflow = workflow;
    }

    public Integer getStepNo() {
        return stepNo;
    }

    public void setStepNo(Integer stepNo) {
        this.stepNo = stepNo;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getWritesMeasure() {
        return writesMeasure;
    }

    public void setWritesMeasure(String writesMeasure) {
        this.writesMeasure = writesMeasure;
    }

    public String getTaskScopeDimension() {
        return taskScopeDimension;
    }

    public void setTaskScopeDimension(String taskScopeDimension) {
        this.taskScopeDimension = taskScopeDimension;
    }

    public String getTaskScopeLevel() {
        return taskScopeLevel;
    }

    public void setTaskScopeLevel(String taskScopeLevel) {
        this.taskScopeLevel = taskScopeLevel;
    }

    public String getEntryDimension() {
        return entryDimension;
    }

    public void setEntryDimension(String entryDimension) {
        this.entryDimension = entryDimension;
    }

    public String getEntryLevel() {
        return entryLevel;
    }

    public void setEntryLevel(String entryLevel) {
        this.entryLevel = entryLevel;
    }

    public String getEditDownToLevel() {
        return editDownToLevel;
    }

    public void setEditDownToLevel(String editDownToLevel) {
        this.editDownToLevel = editDownToLevel;
    }

    public String getDrillDimension() {
        return drillDimension;
    }

    public void setDrillDimension(String drillDimension) {
        this.drillDimension = drillDimension;
    }

    public String getDrillToLevel() {
        return drillToLevel;
    }

    public void setDrillToLevel(String drillToLevel) {
        this.drillToLevel = drillToLevel;
    }

    public String getReferenceMeasures() {
        return referenceMeasures;
    }

    public void setReferenceMeasures(String referenceMeasures) {
        this.referenceMeasures = referenceMeasures;
    }

    public Integer getCutoffOffsetDays() {
        return cutoffOffsetDays;
    }

    public void setCutoffOffsetDays(Integer cutoffOffsetDays) {
        this.cutoffOffsetDays = cutoffOffsetDays;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
