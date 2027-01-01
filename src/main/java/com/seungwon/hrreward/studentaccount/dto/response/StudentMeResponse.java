package com.seungwon.hrreward.studentaccount.dto.response;

import com.seungwon.hrreward.guardian.dto.response.GuardianChildResponse;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.user.domain.ChildOrigin;

/**
 * 학생 본인의 내 정보. 생년월일·보호자·다른 학생 정보는 넣지 않는다 (최소 제공).
 * @param today 수강 중일 때 오늘 등원·하원. 그 밖에는 null
 * @param origin 계정을 만든 쪽 (GUARDIAN: 보호자, SELF: 학생 본인)
 * @param manageable 본인이 비밀번호 변경·계정 삭제를 할 수 있나 (SELF만)
 */
public record StudentMeResponse(Long studentId, String name, Long storeId, String academyName, StudentStatus status,
                                int pointBalance, GuardianChildResponse.Today today, ChildOrigin origin,
                                boolean manageable) {

    public static StudentMeResponse of(Student student, GuardianChildResponse.Today today) {
        ChildOrigin origin = student.getUser().getChildOrigin();
        return new StudentMeResponse(student.getId(), student.getName(), student.getStore().getId(),
                student.getStore().getName(), student.getStatus(), student.getPointBalance(), today, origin,
                origin == ChildOrigin.SELF);
    }
}
