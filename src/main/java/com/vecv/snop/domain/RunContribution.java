package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "run_contribution")
public class RunContribution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "contribution_id", length = 200)
    private String contributionId;

    @Column(name = "source_run", length = 200)
    private String sourceRun;

    @Column(name = "target_run", length = 200)
    private String targetRun;

    @Column(name = "source_measure", length = 200)
    private String sourceMeasure;

    @Column(name = "contribution_mode", length = 200)
    private String contributionMode;

    @Column(name = "contribution_factor", precision = 9, scale = 4)
    private BigDecimal contributionFactor;

    @Column(name = "effective_period", length = 200)
    private String effectivePeriod;

    @Column(name = "status", length = 200)
    private String status;

    @Column(name = "approved_by", length = 200)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "cancelled_by", length = 200)
    private String cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    public String getContributionId() {
        return contributionId;
    }

    public void setContributionId(String contributionId) {
        this.contributionId = contributionId;
    }

    public String getSourceRun() {
        return sourceRun;
    }

    public void setSourceRun(String sourceRun) {
        this.sourceRun = sourceRun;
    }

    public String getTargetRun() {
        return targetRun;
    }

    public void setTargetRun(String targetRun) {
        this.targetRun = targetRun;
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

    public BigDecimal getContributionFactor() {
        return contributionFactor;
    }

    public void setContributionFactor(BigDecimal contributionFactor) {
        this.contributionFactor = contributionFactor;
    }

    public String getEffectivePeriod() {
        return effectivePeriod;
    }

    public void setEffectivePeriod(String effectivePeriod) {
        this.effectivePeriod = effectivePeriod;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(String approvedBy) {
        this.approvedBy = approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(Instant approvedAt) {
        this.approvedAt = approvedAt;
    }

    public String getCancelledBy() {
        return cancelledBy;
    }

    public void setCancelledBy(String cancelledBy) {
        this.cancelledBy = cancelledBy;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
