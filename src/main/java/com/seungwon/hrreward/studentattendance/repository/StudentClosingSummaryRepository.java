package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.StudentClosingSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudentClosingSummaryRepository extends JpaRepository<StudentClosingSummary, Long> {

    @Query("""
            select s from StudentClosingSummary s join fetch s.student st
            where s.closing.id = :closingId
            order by st.name, st.id
            """)
    List<StudentClosingSummary> findByClosing(@Param("closingId") Long closingId);
}
