package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.HourlyWage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HourlyWageRepository extends JpaRepository<HourlyWage, Long> {

    // 시급 행이 하나도 없으면 급여 기능을 쓰지 않는 매장 (마감 때 명세서를 만들지 않는다)
    boolean existsByStoreId(Long storeId);

    // 매장의 모든 시급 행 (매장 기본 + 직원별). 미리보기 계산용
    @Query("select w from HourlyWage w left join fetch w.member where w.store.id = :storeId")
    List<HourlyWage> findAllByStore(@Param("storeId") Long storeId);

    // 매장 기본(memberId null) 또는 그 직원의 이력, 최신 적용일 먼저
    @Query("""
            select w from HourlyWage w join fetch w.createdBy
            where w.store.id = :storeId
              and ((:memberId is null and w.member is null) or w.member.id = :memberId)
            order by w.effectiveFrom desc
            """)
    List<HourlyWage> findHistory(@Param("storeId") Long storeId, @Param("memberId") Long memberId);

    @Query("""
            select count(w) > 0 from HourlyWage w
            where w.store.id = :storeId and w.effectiveFrom = :effectiveFrom
              and ((:memberId is null and w.member is null) or w.member.id = :memberId)
            """)
    boolean existsSameDate(@Param("storeId") Long storeId, @Param("memberId") Long memberId,
                           @Param("effectiveFrom") LocalDate effectiveFrom);

    Optional<HourlyWage> findByIdAndStoreId(Long id, Long storeId);
}
