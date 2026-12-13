package com.seungwon.hrreward.schedule.service;

import com.seungwon.hrreward.schedule.dto.response.ScheduleSwapResponse;

import java.util.Collection;
import java.util.Map;

/**
 * 일정이 대타 요청에 대해 알아야 하는 것 (구현은 shiftswap). 일정 → 대타 방향 의존을 끊으려고 둔 포트.
 * 호출하는 쪽이 그 일정의 현재 담당자 행을 잠근 상태여야 한다
 */
public interface ScheduleSwaps {

    /** 일정별로 지금 보여 줄 대타: 시작 전 열린 요청, 없으면 현재 담당자가 받은 확정 요청 */
    Map<Long, ScheduleSwapResponse> findActive(Collection<Long> scheduleIds);

    /** 확정 대타가 있는 일정의 원래 담당자 (그 일정의 가장 오래된 확정 요청의 원래 담당자) */
    Map<Long, Long> findOriginalMembers(Collection<Long> scheduleIds);

    /** 일정 수정 전: 열린 요청 자동 취소 */
    void beforeScheduleUpdated(Long scheduleId);

    /** 일정 삭제 전: 열린 요청 자동 취소 후, 그 일정을 가리키는 모든 요청의 연결을 끊는다 (FK RESTRICT) */
    void beforeSchedulesDeleted(Collection<Long> scheduleIds, boolean memberLeft);
}
