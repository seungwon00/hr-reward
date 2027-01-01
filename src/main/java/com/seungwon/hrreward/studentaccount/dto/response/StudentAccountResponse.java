package com.seungwon.hrreward.studentaccount.dto.response;

import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.domain.UserStatus;

import java.time.LocalDateTime;

// 보호자가 보는 자녀의 학생 계정. manageable = 이 보호자가 재설정·정지·삭제할 수 있는가 (보호자가 만든 계정만)
public record StudentAccountResponse(String loginId, ChildOrigin origin, UserStatus status, LocalDateTime createdAt,
                                     boolean manageable) {

    public static StudentAccountResponse from(User account) {
        return new StudentAccountResponse(account.getLoginId(), account.getChildOrigin(), account.getStatus(),
                account.getCreatedAt(), account.getChildOrigin() == ChildOrigin.GUARDIAN);
    }
}
