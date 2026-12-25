package com.seungwon.hrreward.coupon.repository;

import com.seungwon.hrreward.coupon.domain.Coupon;
import com.seungwon.hrreward.coupon.domain.CouponStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

    boolean existsByCode(String code);

    // 사용 처리·취소: 쿠폰 행을 잠가 같은 쿠폰에 대한 동시 처리를 직렬화한다 (한 번만 성공)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Coupon c where c.id = :id and c.store.id = :storeId")
    Optional<Coupon> findByIdAndStoreIdForUpdate(@Param("id") Long id, @Param("storeId") Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Coupon c where c.code = :code and c.store.id = :storeId")
    Optional<Coupon> findByCodeAndStoreIdForUpdate(@Param("code") String code, @Param("storeId") Long storeId);

    /**
     * 지급 내역 (직원 쿠폰 + 학원 학생의 교환 쿠폰). status가 null이면 전체.
     * memberId·studentId로 받은 사람을 거른다 (둘 다 null이면 전체).
     * onlyStudents·onlyMembers: 받은 사람 종류로 거른다 (학생 교환 쿠폰만 / 직원·강사 쿠폰만).
     * aliveAt: expires_at > aliveAt (만료 전), deadAt: expires_at <= deadAt (만료) — 둘 다 null이면 만료 조건 없음
     */
    @Query(value = """
            select c from Coupon c left join fetch c.member m left join fetch m.user left join fetch c.student s
              join fetch c.template join fetch c.issuedBy left join fetch c.usedBy left join fetch c.cancelledBy
            where c.store.id = :storeId and (:memberId is null or m.id = :memberId)
              and (:studentId is null or s.id = :studentId)
              and (:onlyStudents = false or s.id is not null)
              and (:onlyMembers = false or m.id is not null)
              and (:status is null or c.status = :status)
              and (:aliveAt is null or c.expiresAt > :aliveAt)
              and (:deadAt is null or c.expiresAt <= :deadAt)
            order by c.issuedAt desc, c.id desc
            """,
            countQuery = """
            select count(c) from Coupon c
            where c.store.id = :storeId and (:memberId is null or c.member.id = :memberId)
              and (:studentId is null or c.student.id = :studentId)
              and (:onlyStudents = false or c.student is not null)
              and (:onlyMembers = false or c.member is not null)
              and (:status is null or c.status = :status)
              and (:aliveAt is null or c.expiresAt > :aliveAt)
              and (:deadAt is null or c.expiresAt <= :deadAt)
            """)
    Page<Coupon> search(@Param("storeId") Long storeId, @Param("memberId") Long memberId,
                        @Param("studentId") Long studentId, @Param("onlyStudents") boolean onlyStudents,
                        @Param("onlyMembers") boolean onlyMembers, @Param("status") CouponStatus status, @Param("aliveAt") LocalDateTime aliveAt,
                        @Param("deadAt") LocalDateTime deadAt, Pageable pageable);

    // 내 쿠폰함 (이 매장에서 받은 것 전체). 탭 분류는 서비스에서 조회 시점 기준으로 한다
    @Query("""
            select c from Coupon c join fetch c.member m join fetch m.user join fetch c.template join fetch c.issuedBy
              left join fetch c.usedBy left join fetch c.cancelledBy
            where c.store.id = :storeId and m.user.id = :userId
            order by c.issuedAt desc, c.id desc
            """)
    List<Coupon> findMine(@Param("storeId") Long storeId, @Param("userId") Long userId);

    @Query("""
            select c from Coupon c join fetch c.member m join fetch m.user join fetch c.issuedBy
              left join fetch c.usedBy left join fetch c.cancelledBy
            where c.id = :id and c.store.id = :storeId and m.user.id = :userId
            """)
    Optional<Coupon> findMineById(@Param("id") Long id, @Param("storeId") Long storeId, @Param("userId") Long userId);

    // 학원 학생이 포인트로 바꾼 쿠폰 (최신순)
    @Query("""
            select c from Coupon c join fetch c.student join fetch c.template join fetch c.issuedBy
              left join fetch c.usedBy left join fetch c.cancelledBy
            where c.store.id = :storeId and c.student.id = :studentId
            order by c.issuedAt desc, c.id desc
            """)
    List<Coupon> findByStudent(@Param("storeId") Long storeId, @Param("studentId") Long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Coupon c where c.id = :id and c.store.id = :storeId and c.student.id = :studentId")
    Optional<Coupon> findStudentCouponForUpdate(@Param("id") Long id, @Param("storeId") Long storeId,
                                                @Param("studentId") Long studentId);

    // 퇴사 시 자동 취소할 사용 가능 쿠폰. 잠가서 동시에 들어온 사용 처리와 직렬화한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from Coupon c
            where c.member.id = :memberId and c.status = com.seungwon.hrreward.coupon.domain.CouponStatus.ISSUED and c.expiresAt > :now
            order by c.id
            """)
    List<Coupon> findAvailableOfMemberForUpdate(@Param("memberId") Long memberId, @Param("now") LocalDateTime now);

    // 매장 선택 화면 배지: 직원별 사용 가능 쿠폰 수 (한 번의 GROUP BY)
    @Query("""
            select c.member.id as memberId, count(c) as count from Coupon c
            where c.member.id in :memberIds and c.status = com.seungwon.hrreward.coupon.domain.CouponStatus.ISSUED and c.expiresAt > :now
            group by c.member.id
            """)
    List<MemberCount> countAvailableByMember(@Param("memberIds") Collection<Long> memberIds,
                                             @Param("now") LocalDateTime now);

    interface MemberCount {
        Long getMemberId();

        Long getCount();
    }

    // 학생 파기 배치: 한 학생의 쿠폰 전부 (포인트 원장 행을 FK로 가리키므로 원장보다 먼저)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Coupon x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
