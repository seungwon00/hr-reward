package com.seungwon.hrreward.coupon.repository;

import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CouponTemplateRepository extends JpaRepository<CouponTemplate, Long> {

    Optional<CouponTemplate> findByIdAndStoreId(Long id, Long storeId);

    // 사용 중인 것 먼저, 최근에 만든 순
    @Query("""
            select t from CouponTemplate t
            where t.store.id = :storeId and (:includeInactive = true or t.active = true)
            order by t.active desc, t.id desc
            """)
    List<CouponTemplate> findByStore(@Param("storeId") Long storeId, @Param("includeInactive") boolean includeInactive);
}
