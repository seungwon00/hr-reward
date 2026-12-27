package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.PayrollStatement;
import com.seungwon.hrreward.store.domain.StoreType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PayrollStatementRepository extends JpaRepository<PayrollStatement, Long> {

    // 그 달의 명세서 전부 (취소된 마감 포함), 최근 마감 먼저 · 사원번호 순
    @Query("""
            select s from PayrollStatement s join fetch s.closing c
            where s.store.id = :storeId and s.periodStart = :periodStart
            order by c.closedAt desc, c.id desc, s.member.id
            """)
    List<PayrollStatement> findByStoreAndPeriod(@Param("storeId") Long storeId,
                                                @Param("periodStart") LocalDate periodStart);

    @Query("""
            select s from PayrollStatement s join fetch s.closing join fetch s.store
            where s.id = :id and s.store.id = :storeId
            """)
    Optional<PayrollStatement> findInStore(@Param("id") Long id, @Param("storeId") Long storeId);

    // 직원 본인의 명세서 전부: 활성 마감의 것만, 최근 달 먼저
    @Query("""
            select s from PayrollStatement s join fetch s.closing c
            where s.member.id = :memberId and c.cancelledAt is null
            order by s.periodStart desc
            """)
    List<PayrollStatement> findActiveOfMember(@Param("memberId") Long memberId);

    // 퇴사한 매장 중 본인 확정 명세서가 있는 곳 (매장 선택 화면의 "명세서 보기")
    @Query("""
            select s.store.id as storeId, s.store.name as storeName, s.store.type as storeType,
                   count(s) as statementCount
            from PayrollStatement s join s.closing c join s.member m
            where m.user.id = :userId and m.status = com.seungwon.hrreward.store.domain.StoreMemberStatus.LEFT
              and c.cancelledAt is null
            group by s.store.id, s.store.name, s.store.type
            order by s.store.name
            """)
    List<FormerStore> findFormerStoresWithStatements(@Param("userId") Long userId);

    interface FormerStore {
        Long getStoreId();

        String getStoreName();

        StoreType getStoreType();

        Long getStatementCount();
    }

    // 직원 본인의 그 달 명세서: 활성 마감의 것만 (취소된 마감의 명세서는 직원에게 보이지 않는다)
    @Query("""
            select s from PayrollStatement s join fetch s.closing c join fetch s.store
            where s.member.id = :memberId and s.periodStart = :periodStart and c.cancelledAt is null
            """)
    Optional<PayrollStatement> findActiveOfMember(@Param("memberId") Long memberId,
                                                  @Param("periodStart") LocalDate periodStart);
}
