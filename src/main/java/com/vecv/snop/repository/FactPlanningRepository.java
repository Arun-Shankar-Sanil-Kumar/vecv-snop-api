package com.vecv.snop.repository;

import com.vecv.snop.domain.FactPlanning;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FactPlanningRepository extends JpaRepository<FactPlanning, Long> {

    List<FactPlanning> findByWorkflowRunAndMeasure(String workflowRun, String measure);

    List<FactPlanning> findByWorkflowRunIsNullAndMeasureInAndDim2Member(Collection<String> measures,
                                                                        String dim2Member);

        List<FactPlanning> findByWorkflowRunIsNullAndMeasureInAndDim1MemberInAndDim2MemberIn(
            Collection<String> measures, Collection<String> dim1Members, Collection<String> dim2Members);

    Optional<FactPlanning> findByWorkflowRunAndMeasureAndPeriodAndDim1MemberAndDim2Member(
            String workflowRun, String measure, String period, String dim1Member, String dim2Member);
}
