package com.seungwon.hrreward.terms.repository;

import com.seungwon.hrreward.terms.domain.Terms;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TermsRepository extends JpaRepository<Terms, Long> {

    // 현재 시행 중인 약관: 타입별로 effective_at <= now 중 가장 최근 버전
    @Query("""
            select t from Terms t
            where t.effectiveAt = (
                select max(t2.effectiveAt) from Terms t2
                where t2.type = t.type and t2.effectiveAt <= :now)
            """)
    List<Terms> findCurrent(@Param("now") LocalDateTime now);
}
