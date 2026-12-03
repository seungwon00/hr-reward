package com.seungwon.hrreward.closing.repository;

import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AttendanceClosingSummaryRepository extends JpaRepository<AttendanceClosingSummary, Long> {

    @Query("""
            select s from AttendanceClosingSummary s join fetch s.member m join fetch m.user
            where s.closing.id = :closingId
            order by m.id
            """)
    List<AttendanceClosingSummary> findByClosingIdWithMember(@Param("closingId") Long closingId);
}
