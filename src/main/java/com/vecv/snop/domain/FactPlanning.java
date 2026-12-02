package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;

@Entity
@Table(name = "fact_planning")
public class FactPlanning {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "fact_id", length = 200)
    private String factId;

    @Column(name = "tenant", length = 200)
    private String tenant;

    @Column(name = "workflow_run", length = 200)
    private String workflowRun;

    @Column(name = "scenario", length = 200)
    private String scenario;

    @Column(name = "measure", length = 200)
    private String measure;

    @Column(name = "period", length = 200)
    private String period;

    @Column(name = "dim1_member", length = 200)
    private String dim1Member;

    @Column(name = "dim2_member", length = 200)
    private String dim2Member;

    @Column(name = "value", precision = 18, scale = 4)
    private BigDecimal value;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    @Column(name = "updated_at")
    private java.time.Instant updatedAt;

    public String getFactId() {
        return factId;
    }

    public void setFactId(String factId) {
        this.factId = factId;
    }

    public String getTenant() {
        return tenant;
    }

    public void setTenant(String tenant) {
        this.tenant = tenant;
    }

    public String getWorkflowRun() {
        return workflowRun;
    }

    public void setWorkflowRun(String workflowRun) {
        this.workflowRun = workflowRun;
    }

    public String getScenario() {
        return scenario;
    }

    public void setScenario(String scenario) {
        this.scenario = scenario;
    }

    public String getMeasure() {
        return measure;
    }

    public void setMeasure(String measure) {
        this.measure = measure;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public String getDim1Member() {
        return dim1Member;
    }

    public void setDim1Member(String dim1Member) {
        this.dim1Member = dim1Member;
    }

    public String getDim2Member() {
        return dim2Member;
    }

    public void setDim2Member(String dim2Member) {
        this.dim2Member = dim2Member;
    }

    public BigDecimal getValue() {
        return value;
    }

    public void setValue(BigDecimal value) {
        this.value = value;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public java.time.Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(java.time.Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
