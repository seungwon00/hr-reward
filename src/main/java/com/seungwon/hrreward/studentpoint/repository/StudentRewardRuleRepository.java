package com.seungwon.hrreward.studentpoint.repository;

import com.seungwon.hrreward.studentpoint.domain.StudentRewardRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudentRewardRuleRepository extends JpaRepository<StudentRewardRule, Long> {

    Optional<StudentRewardRule> findByIdAndStoreId(Long id, Long storeId);

    // 켜진 규칙 먼저, 만든 순서
    @Query("select r from StudentRewardRule r where r.store.id = :storeId order by r.active desc, r.id")
    List<StudentRewardRule> findByStore(@Param("storeId") Long storeId);

    List<StudentRewardRule> findByStoreIdAndActiveTrueOrderById(Long storeId);
}
