package com.vecv.snop.repository;

import com.vecv.snop.domain.Measure;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MeasureRepository extends JpaRepository<Measure, Long> {

    Optional<Measure> findByMeasureId(String measureId);
}