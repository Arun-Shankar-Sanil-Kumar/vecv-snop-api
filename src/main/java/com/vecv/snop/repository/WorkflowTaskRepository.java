package com.vecv.snop.repository;

import com.vecv.snop.domain.WorkflowTask;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkflowTaskRepository extends JpaRepository<WorkflowTask, Long> {

    Optional<WorkflowTask> findFirstByWorkflowRunAndScopeDim1MemberAndTaskScopeLevelOrderByIdAsc(
            String workflowRun, String scopeDim1Member, String taskScopeLevel);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select task from WorkflowTask task where task.workflowRun = :workflowRun "
            + "and task.scopeDim1Member = :scopeDim1Member "
            + "and task.taskScopeLevel = :taskScopeLevel order by task.id asc")
        List<WorkflowTask> findLockedByWorkflowRunAndScopeDim1MemberAndTaskScopeLevel(
            @Param("workflowRun") String workflowRun,
            @Param("scopeDim1Member") String scopeDim1Member,
            @Param("taskScopeLevel") String taskScopeLevel,
            Pageable pageable);

    List<WorkflowTask> findByWorkflowRun(String workflowRun);
}