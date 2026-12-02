package com.vecv.snop.repository;

import com.vecv.snop.domain.TimePeriod;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimePeriodRepository extends JpaRepository<TimePeriod, Long> {

    Optional<TimePeriod> findByPeriodId(String periodId);
}