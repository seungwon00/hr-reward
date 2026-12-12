package com.seungwon.hrreward.terms.repository;

import com.seungwon.hrreward.terms.domain.Terms;
import com.seungwon.hrreward.terms.domain.UserTermsAgreement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface UserTermsAgreementRepository extends JpaRepository<UserTermsAgreement, Long> {

    List<UserTermsAgreement> findByUserId(Long userId);

    // 재동의가 필요한 약관: 현재 시행 중인 필수 약관 중 이 사용자의 동의 행이 없는 것.
    // 재동의 API·화면은 첫 약관 개정 때 만든다 (설계 문서 정할 것 3)
    @Query("""
            select t from Terms t
            where t.required = true
              and t.effectiveAt = (
                  select max(t2.effectiveAt) from Terms t2
                  where t2.type = t.type and t2.effectiveAt <= :now)
              and not exists (
                  select 1 from UserTermsAgreement a
                  where a.user.id = :userId and a.terms = t)
            """)
    List<Terms> findMissingRequired(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
