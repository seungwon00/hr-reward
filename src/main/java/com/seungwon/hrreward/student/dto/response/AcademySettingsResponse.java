package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.AcademySettings;

/**
 * @param recommendSixDigitPin 활성 학생이 50명을 넘었는데 4자리 PIN이면 true ("6자리 PIN을 권해요" 안내)
 */
public record AcademySettingsResponse(int studentLateGraceMinutes, int studentEarlyLeaveGraceMinutes, int pinLength,
                                      boolean kioskShowPoints, int retentionDaysAfterLeave, long activeStudentCount,
                                      boolean recommendSixDigitPin) {

    public static AcademySettingsResponse of(AcademySettings settings, long activeStudentCount) {
        return new AcademySettingsResponse(settings.getStudentLateGraceMinutes(),
                settings.getStudentEarlyLeaveGraceMinutes(), settings.getPinLength(), settings.isKioskShowPoints(),
                settings.getRetentionDaysAfterLeave(), activeStudentCount,
                settings.recommendsSixDigitPin(activeStudentCount));
    }
}
