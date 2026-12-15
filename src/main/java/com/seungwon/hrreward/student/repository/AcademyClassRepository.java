package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.AcademyClass;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AcademyClassRepository extends JpaRepository<AcademyClass, Long> {

    Optional<AcademyClass> findByIdAndStoreId(Long id, Long storeId);

    // 시간표 교체·수강 등록을 반 단위로 직렬화한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AcademyClass c where c.id = :id and c.store.id = :storeId")
    Optional<AcademyClass> findByIdAndStoreIdForUpdate(@Param("id") Long id, @Param("storeId") Long storeId);

    List<AcademyClass> findAllByIdInAndStoreId(Collection<Long> ids, Long storeId);

    // 운영 중인 반 먼저, 이름 순
    @Query("""
            select c from AcademyClass c left join fetch c.teacher t left join fetch t.user
            where c.store.id = :storeId and (:includeInactive = true or c.active = true)
            order by c.active desc, c.name, c.id
            """)
    List<AcademyClass> findByStore(@Param("storeId") Long storeId, @Param("includeInactive") boolean includeInactive);

    @Query("""
            select c from AcademyClass c
            where c.store.id = :storeId and c.teacher.id = :memberId and c.active = true
            order by c.name, c.id
            """)
    List<AcademyClass> findActiveByTeacher(@Param("storeId") Long storeId, @Param("memberId") Long memberId);

    boolean existsByStoreIdAndNameAndActiveTrue(Long storeId, String name);
}
