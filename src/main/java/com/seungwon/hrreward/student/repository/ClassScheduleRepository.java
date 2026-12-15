package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.ClassSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, Long> {

    // date 이후에도 유효한(아직 끝나지 않은) 행. 현재·예정 시간표
    @Query("""
            select s from ClassSchedule s
            where s.academyClass.id in :classIds and (s.validTo is null or s.validTo >= :date)
            order by s.validFrom, s.dayOfWeek, s.startTime
            """)
    List<ClassSchedule> findValidFrom(@Param("classIds") Collection<Long> classIds, @Param("date") LocalDate date);

    // [from, to]와 유효 기간이 겹치는 행 (회차 계산용)
    @Query("""
            select s from ClassSchedule s join fetch s.academyClass
            where s.academyClass.id in :classIds and s.validFrom <= :to and (s.validTo is null or s.validTo >= :from)
            order by s.startTime, s.id
            """)
    List<ClassSchedule> findOverlapping(@Param("classIds") Collection<Long> classIds, @Param("from") LocalDate from,
                                        @Param("to") LocalDate to);

    Optional<ClassSchedule> findByIdAndAcademyClassStoreId(Long id, Long storeId);
}
