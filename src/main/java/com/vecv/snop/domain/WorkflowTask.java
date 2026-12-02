package com.vecv.snop.domain;

import com.vecv.snop.domain.enums.TaskStatus;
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
import java.time.LocalDate;

@Entity
@Table(name = "workflow_task")
public class WorkflowTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", length = 200)
    private String taskId;

    @Column(name = "workflow_run", length = 200)
    private String workflowRun;

    @Column(name = "workflow_step", length = 200)
    private String workflowStep;

    @Column(name = "task_scope_level", length = 200)
    private String taskScopeLevel;

    @Column(name = "scope_dim1_member", length = 200)
    private String scopeDim1Member;

    @Column(name = "scope_dim2_member", length = 200)
    private String scopeDim2Member;

    @Column(name = "owner_user", length = 200)
    private String ownerUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private TaskStatus status;

    @Column(name = "cutoff_date")
    private LocalDate cutoffDate;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public String getWorkflowRun() {
        return workflowRun;
    }

    public void setWorkflowRun(String workflowRun) {
        this.workflowRun = workflowRun;
    }

    public String getWorkflowStep() {
        return workflowStep;
    }

    public void setWorkflowStep(String workflowStep) {
        this.workflowStep = workflowStep;
    }

    public String getTaskScopeLevel() {
        return taskScopeLevel;
    }

    public void setTaskScopeLevel(String taskScopeLevel) {
        this.taskScopeLevel = taskScopeLevel;
    }

    public String getScopeDim1Member() {
        return scopeDim1Member;
    }

    public void setScopeDim1Member(String scopeDim1Member) {
        this.scopeDim1Member = scopeDim1Member;
    }

    public String getScopeDim2Member() {
        return scopeDim2Member;
    }

    public void setScopeDim2Member(String scopeDim2Member) {
        this.scopeDim2Member = scopeDim2Member;
    }

    public String getOwnerUser() {
        return ownerUser;
    }

    public void setOwnerUser(String ownerUser) {
        this.ownerUser = ownerUser;
    }

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public LocalDate getCutoffDate() {
        return cutoffDate;
    }

    public void setCutoffDate(LocalDate cutoffDate) {
        this.cutoffDate = cutoffDate;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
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
