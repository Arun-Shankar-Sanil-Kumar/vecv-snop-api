package com.vecv.snop.repository;

import com.vecv.snop.domain.DimensionMember;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DimensionMemberRepository extends JpaRepository<DimensionMember, Long> {

    Optional<DimensionMember> findByMemberId(String memberId);

    Optional<DimensionMember> findByCodeAndLevel(String code, String level);

    List<DimensionMember> findByDimensionAndLevel(String dimension, String level);

    List<DimensionMember> findByParentAndLevel(String parent, String level);

    List<DimensionMember> findByLevel(String level);
}