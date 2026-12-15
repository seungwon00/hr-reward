package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.AcademyHoliday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AcademyHolidayRepository extends JpaRepository<AcademyHoliday, Long> {

    Optional<AcademyHoliday> findByIdAndStoreId(Long id, Long storeId);

    @Query("""
            select h from AcademyHoliday h left join fetch h.academyClass
            where h.store.id = :storeId and h.holidayDate between :from and :to
            order by h.holidayDate, h.id
            """)
    List<AcademyHoliday> findBetween(@Param("storeId") Long storeId, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

    @Query("""
            select count(h) > 0 from AcademyHoliday h left join h.academyClass c
            where h.store.id = :storeId and h.holidayDate = :date
              and ((:classId is null and c is null) or c.id = :classId)
            """)
    boolean existsSame(@Param("storeId") Long storeId, @Param("date") LocalDate date, @Param("classId") Long classId);
}
