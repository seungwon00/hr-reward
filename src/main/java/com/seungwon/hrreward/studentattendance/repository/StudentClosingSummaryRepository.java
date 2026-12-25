package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.StudentClosingSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    // 학생 파기 배치: 한 학생의 마감 결과 줄 (마감 자체는 학원 단위라 남는다)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from StudentClosingSummary x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
