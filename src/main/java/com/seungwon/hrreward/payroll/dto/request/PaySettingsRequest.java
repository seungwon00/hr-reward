package com.seungwon.hrreward.payroll.dto.request;

import com.seungwon.hrreward.payroll.domain.WorkforceSize;
import jakarta.validation.constraints.NotNull;

// 매장 급여 설정: 상시 근로자 5인 이상 여부, 직원에게 예상 급여 보여 주기
public record PaySettingsRequest(
        @NotNull
        WorkforceSize workforceSize,
        @NotNull
        Boolean payrollVisibleToEmployees
) {
}
