package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.StudentGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudentGroupRepository extends JpaRepository<StudentGroup, Long> {

    Optional<StudentGroup> findByIdAndStoreId(Long id, Long storeId);

    // 열린 소속 반, 화면 순서대로
    @Query("select g from StudentGroup g where g.store.id = :storeId and g.closedAt is null order by g.sortOrder, g.id")
    List<StudentGroup> findOpen(@Param("storeId") Long storeId);

    @Query("select coalesce(max(g.sortOrder), 0) from StudentGroup g where g.store.id = :storeId and g.closedAt is null")
    int maxOpenSortOrder(@Param("storeId") Long storeId);

    boolean existsByStoreIdAndNameAndClosedAtIsNull(Long storeId, String name);
}
