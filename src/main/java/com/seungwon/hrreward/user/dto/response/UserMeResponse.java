package com.seungwon.hrreward.user.dto.response;

import com.seungwon.hrreward.user.domain.AccountType;
import com.seungwon.hrreward.user.domain.User;

// 일반 계정은 email, 학생 계정(CHILD)은 loginId가 있고 나머지 하나는 null
public record UserMeResponse(Long userId, String name, AccountType accountType, String email, String loginId,
                             boolean emailVerified) {

    public static UserMeResponse from(User user) {
        return new UserMeResponse(user.getId(), user.getName(), user.getAccountType(), user.getEmail(),
                user.getLoginId(), user.isEmailVerified());
    }
}
