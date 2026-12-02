package com.vecv.snop.domain;

import com.vecv.snop.domain.enums.CombinationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "planning_combination")
public class PlanningCombination {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "combo_id", length = 200)
    private String comboId;

    @Column(name = "tenant", length = 200)
    private String tenant;

    @Column(name = "dim1_member", length = 200)
    private String dim1Member;

    @Column(name = "dim2_dimension", length = 200)
    private String dim2Dimension;

    @Column(name = "dim2_member", length = 200)
    private String dim2Member;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private CombinationStatus status;

    @Column(name = "note", columnDefinition = "text")
    private String note;

    public String getComboId() {
        return comboId;
    }

    public void setComboId(String comboId) {
        this.comboId = comboId;
    }

    public String getTenant() {
        return tenant;
    }

    public void setTenant(String tenant) {
        this.tenant = tenant;
    }

    public String getDim1Member() {
        return dim1Member;
    }

    public void setDim1Member(String dim1Member) {
        this.dim1Member = dim1Member;
    }

    public String getDim2Dimension() {
        return dim2Dimension;
    }

    public void setDim2Dimension(String dim2Dimension) {
        this.dim2Dimension = dim2Dimension;
    }

    public String getDim2Member() {
        return dim2Member;
    }

    public void setDim2Member(String dim2Member) {
        this.dim2Member = dim2Member;
    }

    public CombinationStatus getStatus() {
        return status;
    }

    public void setStatus(CombinationStatus status) {
        this.status = status;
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
