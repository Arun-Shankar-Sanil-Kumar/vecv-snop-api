package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cycle_flow")
public class CycleFlow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cycle_flow_id", length = 200)
    private String cycleFlowId;

    @Column(name = "cycle_type", length = 200)
    private String cycleType;

    @Column(name = "child_workflow", length = 200)
    private String childWorkflow;

    @Column(name = "planning_horizon", length = 200)
    private String planningHorizon;

    @Column(name = "source_measure", length = 200)
    private String sourceMeasure;

    @Column(name = "contribution_mode", length = 200)
    private String contributionMode;

    @Column(name = "sequence_no")
    private Integer sequenceNo;

    @Column(name = "is_active")
    private Boolean isActive;

    public String getCycleFlowId() {
        return cycleFlowId;
    }

    public void setCycleFlowId(String cycleFlowId) {
        this.cycleFlowId = cycleFlowId;
    }

    public String getCycleType() {
        return cycleType;
    }

    public void setCycleType(String cycleType) {
        this.cycleType = cycleType;
    }

    public String getChildWorkflow() {
        return childWorkflow;
    }

    public void setChildWorkflow(String childWorkflow) {
        this.childWorkflow = childWorkflow;
    }

    public String getPlanningHorizon() {
        return planningHorizon;
    }

    public void setPlanningHorizon(String planningHorizon) {
        this.planningHorizon = planningHorizon;
    }

    public String getSourceMeasure() {
        return sourceMeasure;
    }

    public void setSourceMeasure(String sourceMeasure) {
        this.sourceMeasure = sourceMeasure;
    }

    public String getContributionMode() {
        return contributionMode;
    }

    public void setContributionMode(String contributionMode) {
        this.contributionMode = contributionMode;
    }

    public Integer getSequenceNo() {
        return sequenceNo;
    }

    public void setSequenceNo(Integer sequenceNo) {
        this.sequenceNo = sequenceNo;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
