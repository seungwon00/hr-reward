package com.seungwon.hrreward.reward.repository;

import com.seungwon.hrreward.reward.domain.RewardRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RewardRuleRepository extends JpaRepository<RewardRule, Long> {

    Optional<RewardRule> findByIdAndStoreId(Long id, Long storeId);

    // 켜진 규칙 먼저, 만든 순
    @Query("""
            select r from RewardRule r join fetch r.couponTemplate
            where r.store.id = :storeId
            order by r.active desc, r.id
            """)
    List<RewardRule> findByStore(@Param("storeId") Long storeId);

    @Query("""
            select r from RewardRule r join fetch r.couponTemplate
            where r.store.id = :storeId and r.active = true
            order by r.id
            """)
    List<RewardRule> findActiveByStore(@Param("storeId") Long storeId);
}
