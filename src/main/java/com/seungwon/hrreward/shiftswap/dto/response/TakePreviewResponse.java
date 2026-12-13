package com.seungwon.hrreward.shiftswap.dto.response;

import com.seungwon.hrreward.shiftswap.domain.WeeklyWorkWarning;

import java.time.LocalDate;
import java.util.List;

// 받기 전 확인: 받는 사람의 그 주(월~일) 소정근로 시간(이 매장 일정 합, 분). 경고만 하고 막지는 않는다
public record TakePreviewResponse(Long swapId, LocalDate weekStart, long weekMinutesBefore, long weekMinutesAfter,
                                  List<WeeklyWorkWarning> warnings) {
}
