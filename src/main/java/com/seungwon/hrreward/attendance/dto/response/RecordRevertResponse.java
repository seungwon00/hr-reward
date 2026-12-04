package com.seungwon.hrreward.attendance.dto.response;

/**
 * 되돌리기 결과. voided: 나중에 추가한 기록이라 무효 처리됨.
 * item: 되돌린 뒤의 근무 항목. 무효 처리된 일정 외 기록이면 근무 항목이 사라져 null, 일정이 있으면 기록 없는 일정
 */
public record RecordRevertResponse(Long attendanceId, boolean voided, WorkItemResponse item) {
}
