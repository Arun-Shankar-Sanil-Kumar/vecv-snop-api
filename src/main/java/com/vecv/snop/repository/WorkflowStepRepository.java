package com.vecv.snop.repository;

import com.vecv.snop.domain.WorkflowStep;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowStepRepository extends JpaRepository<WorkflowStep, Long> {

}
