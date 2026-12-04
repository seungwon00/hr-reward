package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.AttendanceCorrectionMode;
import com.seungwon.hrreward.store.domain.Store;

public record AttendanceSettingsResponse(int lateGraceMinutes, int earlyLeaveGraceMinutes,
                                         AttendanceCorrectionMode correctionMode) {

    public static AttendanceSettingsResponse from(Store store) {
        return new AttendanceSettingsResponse(store.getLateGraceMinutes(), store.getEarlyLeaveGraceMinutes(),
                store.getAttendanceCorrectionMode());
    }
}
