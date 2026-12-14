package com.seungwon.hrreward.closing.repository;

import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceClosingRepository extends JpaRepository<AttendanceClosing, Long> {

    // 취소되지 않은 마감
    @Query("""
            select c from AttendanceClosing c
            where c.store.id = :storeId and c.periodStart = :periodStart and c.cancelledAt is null
            """)
    Optional<AttendanceClosing> findActive(@Param("storeId") Long storeId, @Param("periodStart") LocalDate periodStart);

    // [from, to] 날짜와 겹치는 활성 마감
    @Query("""
            select c from AttendanceClosing c
            where c.store.id = :storeId and c.cancelledAt is null and c.periodStart <= :to and c.periodEnd >= :from
            order by c.periodStart
            """)
    List<AttendanceClosing> findActiveOverlapping(@Param("storeId") Long storeId,
                                                  @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select count(c) > 0 from AttendanceClosing c
            where c.store.id = :storeId and c.cancelledAt is null and c.periodStart <= :to and c.periodEnd >= :from
            """)
    boolean existsActiveOverlapping(@Param("storeId") Long storeId,
                                    @Param("from") LocalDate from, @Param("to") LocalDate to);

    // 이 날짜 이후(포함)에 끝나는 활성 마감이 있는지: 그 날부터 적용되는 값(시급 등)이 마감된 기간에 영향을 주는지
    @Query("""
            select count(c) > 0 from AttendanceClosing c
            where c.store.id = :storeId and c.cancelledAt is null and c.periodEnd >= :date
            """)
    boolean existsActiveEndingOnOrAfter(@Param("storeId") Long storeId, @Param("date") LocalDate date);

    // 같은 기간의 마감·취소 이력 (취소된 것 포함), 최신순
    @Query("""
            select c from AttendanceClosing c join fetch c.closedBy left join fetch c.cancelledBy
            where c.store.id = :storeId and c.periodStart = :periodStart
            order by c.id desc
            """)
    List<AttendanceClosing> findHistory(@Param("storeId") Long storeId, @Param("periodStart") LocalDate periodStart);
}
