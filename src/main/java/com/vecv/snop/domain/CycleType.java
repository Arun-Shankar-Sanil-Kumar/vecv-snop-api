package com.vecv.snop.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cycle_type")
public class CycleType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cycle_type_id", length = 200)
    private String cycleTypeId;

    @Column(name = "tenant", length = 200)
    private String tenant;

    @Column(name = "code", length = 200)
    private String code;

    @Column(name = "name", length = 200)
    private String name;

    @Column(name = "cadence", length = 200)
    private String cadence;

    @Column(name = "default_planning_horizon", length = 200)
    private String defaultPlanningHorizon;

    @Column(name = "default_scenario", length = 200)
    private String defaultScenario;

    @Column(name = "consolidation_grain", length = 200)
    private String consolidationGrain;

    @Column(name = "consolidated_measure", length = 200)
    private String consolidatedMeasure;

    @Column(name = "base_period_offset")
    private Integer basePeriodOffset;

    @Column(name = "is_active")
    private Boolean isActive;

    public String getCycleTypeId() {
        return cycleTypeId;
    }

    public void setCycleTypeId(String cycleTypeId) {
        this.cycleTypeId = cycleTypeId;
    }

    public String getTenant() {
        return tenant;
    }

    public void setTenant(String tenant) {
        this.tenant = tenant;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCadence() {
        return cadence;
    }

    public void setCadence(String cadence) {
        this.cadence = cadence;
    }

    public String getDefaultPlanningHorizon() {
        return defaultPlanningHorizon;
    }

    public void setDefaultPlanningHorizon(String defaultPlanningHorizon) {
        this.defaultPlanningHorizon = defaultPlanningHorizon;
    }

    public String getDefaultScenario() {
        return defaultScenario;
    }

    public void setDefaultScenario(String defaultScenario) {
        this.defaultScenario = defaultScenario;
    }

    public String getConsolidationGrain() {
        return consolidationGrain;
    }

    public void setConsolidationGrain(String consolidationGrain) {
        this.consolidationGrain = consolidationGrain;
    }

    public String getConsolidatedMeasure() {
        return consolidatedMeasure;
    }

    public void setConsolidatedMeasure(String consolidatedMeasure) {
        this.consolidatedMeasure = consolidatedMeasure;
    }

    public Integer getBasePeriodOffset() {
        return basePeriodOffset;
    }

    public void setBasePeriodOffset(Integer basePeriodOffset) {
        this.basePeriodOffset = basePeriodOffset;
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
