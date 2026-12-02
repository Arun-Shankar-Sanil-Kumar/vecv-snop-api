package com.vecv.snop.domain;

import com.vecv.snop.domain.enums.Grain;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "time_period")
public class TimePeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "period_id", length = 200)
    private String periodId;

    @Enumerated(EnumType.STRING)
    @Column(name = "grain", nullable = false, length = 32)
    private Grain grain;

    @Column(name = "label", length = 200)
    private String label;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "parent_period", length = 200)
    private String parentPeriod;

    @Column(name = "sequence_in_parent")
    private Integer sequenceInParent;

    @Column(name = "calendar_year")
    private Integer calendarYear;

    @Column(name = "calendar_month")
    private Integer calendarMonth;

    @Column(name = "fiscal_year", length = 200)
    private String fiscalYear;

    @Column(name = "fiscal_quarter")
    private Integer fiscalQuarter;

    @Column(name = "fiscal_month_no")
    private Integer fiscalMonthNo;

    public String getPeriodId() {
        return periodId;
    }

    public void setPeriodId(String periodId) {
        this.periodId = periodId;
    }

    public Grain getGrain() {
        return grain;
    }

    public void setGrain(Grain grain) {
        this.grain = grain;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getParentPeriod() {
        return parentPeriod;
    }

    public void setParentPeriod(String parentPeriod) {
        this.parentPeriod = parentPeriod;
    }

    public Integer getSequenceInParent() {
        return sequenceInParent;
    }

    public void setSequenceInParent(Integer sequenceInParent) {
        this.sequenceInParent = sequenceInParent;
    }

    public Integer getCalendarYear() {
        return calendarYear;
    }

    public void setCalendarYear(Integer calendarYear) {
        this.calendarYear = calendarYear;
    }

    public Integer getCalendarMonth() {
        return calendarMonth;
    }

    public void setCalendarMonth(Integer calendarMonth) {
        this.calendarMonth = calendarMonth;
    }

    public String getFiscalYear() {
        return fiscalYear;
    }

    public void setFiscalYear(String fiscalYear) {
        this.fiscalYear = fiscalYear;
    }

    public Integer getFiscalQuarter() {
        return fiscalQuarter;
    }

    public void setFiscalQuarter(Integer fiscalQuarter) {
        this.fiscalQuarter = fiscalQuarter;
    }

    public Integer getFiscalMonthNo() {
        return fiscalMonthNo;
    }

    public void setFiscalMonthNo(Integer fiscalMonthNo) {
        this.fiscalMonthNo = fiscalMonthNo;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
