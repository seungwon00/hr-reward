package com.seungwon.hrreward.attendance.dto.request;

import jakarta.validation.constraints.Size;

// 거절 메모는 선택
public record CorrectionRejectRequest(@Size(max = 200) String note) {
}
