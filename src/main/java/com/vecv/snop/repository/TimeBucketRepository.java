package com.vecv.snop.repository;

import com.vecv.snop.domain.TimeBucket;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimeBucketRepository extends JpaRepository<TimeBucket, Long> {

    List<TimeBucket> findByWorkflowRunOrderBySequenceNoAsc(String workflowRun);
}