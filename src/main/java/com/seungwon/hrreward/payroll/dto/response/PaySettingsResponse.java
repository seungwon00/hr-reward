package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.StorePaySettings;
import com.seungwon.hrreward.payroll.domain.WorkforceSize;

// workforceSize가 null이면 아직 안 고름 (가산 없이 계산하고 경고, 시급을 쓰는 매장은 마감 불가)
public record PaySettingsResponse(WorkforceSize workforceSize, boolean payrollVisibleToEmployees, int payDay,
                                  int payMonthOffset) {

    public static PaySettingsResponse from(StorePaySettings settings) {
        return new PaySettingsResponse(settings.getWorkforceSize(), settings.isPayrollVisibleToEmployees(),
                settings.getPayDay(), settings.getPayMonthOffset());
    }
}
