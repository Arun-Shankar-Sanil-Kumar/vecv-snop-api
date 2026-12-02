package com.vecv.snop.repository;

import com.vecv.snop.domain.WorkflowVersion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowVersionRepository extends JpaRepository<WorkflowVersion, Long> {

}
