package com.vecv.snop.repository;

import com.vecv.snop.domain.PlanningCombination;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanningCombinationRepository extends JpaRepository<PlanningCombination, Long> {

    List<PlanningCombination> findByDim2Member(String dim2Member);

    List<PlanningCombination> findByStatus(com.vecv.snop.domain.enums.CombinationStatus status);
}