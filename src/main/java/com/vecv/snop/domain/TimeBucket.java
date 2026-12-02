package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "time_bucket")
public class TimeBucket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "time_bucket_id", length = 200)
    private String timeBucketId;

    @Column(name = "workflow_run", length = 200)
    private String workflowRun;

    @Column(name = "period", length = 200)
    private String period;

    @Column(name = "sequence_no")
    private Integer sequenceNo;

    @Column(name = "is_editable")
    private Boolean isEditable;

    @Column(name = "is_locked")
    private Boolean isLocked;

    public String getTimeBucketId() {
        return timeBucketId;
    }

    public void setTimeBucketId(String timeBucketId) {
        this.timeBucketId = timeBucketId;
    }

    public String getWorkflowRun() {
        return workflowRun;
    }

    public void setWorkflowRun(String workflowRun) {
        this.workflowRun = workflowRun;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public Integer getSequenceNo() {
        return sequenceNo;
    }

    public void setSequenceNo(Integer sequenceNo) {
        this.sequenceNo = sequenceNo;
    }

    public Boolean getIsEditable() {
        return isEditable;
    }

    public void setIsEditable(Boolean isEditable) {
        this.isEditable = isEditable;
    }

    public Boolean getIsLocked() {
        return isLocked;
    }

    public void setIsLocked(Boolean isLocked) {
        this.isLocked = isLocked;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
