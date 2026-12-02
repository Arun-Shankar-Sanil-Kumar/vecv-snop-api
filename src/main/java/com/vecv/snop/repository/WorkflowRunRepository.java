package com.vecv.snop.repository;

import com.vecv.snop.domain.WorkflowRun;
import com.vecv.snop.domain.enums.RunStatus;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkflowRunRepository extends JpaRepository<WorkflowRun, Long> {

    List<WorkflowRun> findByWorkflow(String workflow);

    Optional<WorkflowRun> findByWorkflowRunId(String workflowRunId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from WorkflowRun run where run.workflowRunId = :workflowRunId")
    Optional<WorkflowRun> findLockedByWorkflowRunId(@Param("workflowRunId") String workflowRunId);

    List<WorkflowRun> findByStatusOrderByStartedAtDesc(RunStatus status);
}
