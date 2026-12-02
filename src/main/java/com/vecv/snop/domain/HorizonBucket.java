package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "horizon_bucket")
public class HorizonBucket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "horizon_bucket_id", length = 200)
    private String horizonBucketId;

    @Column(name = "planning_horizon", length = 200)
    private String planningHorizon;

    @Column(name = "sequence_no")
    private Integer sequenceNo;

    @Column(name = "offset_type", length = 200)
    private String offsetType;

    @Column(name = "offset_n")
    private Integer offsetN;

    @Column(name = "grain", length = 200)
    private String grain;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    public String getHorizonBucketId() {
        return horizonBucketId;
    }

    public void setHorizonBucketId(String horizonBucketId) {
        this.horizonBucketId = horizonBucketId;
    }

    public String getPlanningHorizon() {
        return planningHorizon;
    }

    public void setPlanningHorizon(String planningHorizon) {
        this.planningHorizon = planningHorizon;
    }

    public Integer getSequenceNo() {
        return sequenceNo;
    }

    public void setSequenceNo(Integer sequenceNo) {
        this.sequenceNo = sequenceNo;
    }

    public String getOffsetType() {
        return offsetType;
    }

    public void setOffsetType(String offsetType) {
        this.offsetType = offsetType;
    }

    public Integer getOffsetN() {
        return offsetN;
    }

    public void setOffsetN(Integer offsetN) {
        this.offsetN = offsetN;
    }

    public String getGrain() {
        return grain;
    }

    public void setGrain(String grain) {
        this.grain = grain;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
