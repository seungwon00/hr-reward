package com.seungwon.hrreward.attendance.repository;

import com.seungwon.hrreward.attendance.domain.AttendanceRecordHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AttendanceRecordHistoryRepository extends JpaRepository<AttendanceRecordHistory, Long> {

    // 기록 하나의 이력: 기록에 대한 행동 + 그 기록을 가리키는 요청의 행동(승인 전 추가 요청 포함), 오래된 순
    @Query("""
            select h from AttendanceRecordHistory h join fetch h.actor
            where h.record.id = :recordId
               or h.request.id in (select q.id from AttendanceCorrectionRequest q where q.record.id = :recordId)
            order by h.id
            """)
    List<AttendanceRecordHistory> findOfRecord(@Param("recordId") Long recordId);

    /**
     * 기록별 마지막 반영(바로 수정·추가·승인) 이력. 마감 화면의 "수정한 사람·사유"에 쓴다.
     * 기록 수와 관계없이 한 번에 읽는다
     */
    @Query("""
            select h from AttendanceRecordHistory h join fetch h.actor
            where h.record.id in :recordIds
              and h.id = (select max(h2.id) from AttendanceRecordHistory h2
                          where h2.record.id = h.record.id
                            and h2.action in (com.seungwon.hrreward.attendance.domain.CorrectionAction.EDITED,
                                              com.seungwon.hrreward.attendance.domain.CorrectionAction.ADDED,
                                              com.seungwon.hrreward.attendance.domain.CorrectionAction.APPROVED))
            """)
    List<AttendanceRecordHistory> findLatestAppliedOfRecords(@Param("recordIds") Collection<Long> recordIds);
}
