package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentRepository extends JpaRepository<Student, Long> {

    Optional<Student> findByIdAndStoreId(Long id, Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id and s.store.id = :storeId")
    Optional<Student> findByIdAndStoreIdForUpdate(@Param("id") Long id, @Param("storeId") Long storeId);

    boolean existsByStoreIdAndPinHmac(Long storeId, String pinHmac);

    // 학생 월 마감: 학원의 학생 행을 id 순으로 잠가 그 사이 출석 수정·적립과 직렬화한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.store.id = :storeId and s.id in :ids order by s.id")
    List<Student> findAllForUpdate(@Param("storeId") Long storeId, @Param("ids") Collection<Long> ids);

    Optional<Student> findByStoreIdAndPinHmacAndStatus(Long storeId, String pinHmac, StudentStatus status);

    long countByStoreIdAndStatus(Long storeId, StudentStatus status);

    // 이름 순. q가 있으면 이름에 포함된 학생만, groupId가 있으면 그 소속 반 학생만
    @Query("""
            select s from Student s left join fetch s.group
            where s.store.id = :storeId and s.status in :statuses
              and (:q is null or s.name like concat('%', :q, '%'))
              and (:groupId is null or s.group.id = :groupId)
            order by s.name, s.id
            """)
    List<Student> search(@Param("storeId") Long storeId, @Param("statuses") Collection<StudentStatus> statuses,
                         @Param("q") String q, @Param("groupId") Long groupId);

    // 소속 반별 학생 수 [groupId, count]
    @Query("select s.group.id, count(s) from Student s where s.store.id = :storeId and s.group is not null group by s.group.id")
    List<Object[]> countByGroup(@Param("storeId") Long storeId);

    long countByStoreIdAndGroupId(Long storeId, Long groupId);

    // 소속 반을 닫으면 그 반 학생은 소속 없음으로
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Student s set s.group = null where s.store.id = :storeId and s.group.id = :groupId")
    int clearGroup(@Param("storeId") Long storeId, @Param("groupId") Long groupId);
}
