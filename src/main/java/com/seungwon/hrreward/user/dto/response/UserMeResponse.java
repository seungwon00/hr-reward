package com.seungwon.hrreward.user.dto.response;

import com.seungwon.hrreward.user.domain.User;

public record UserMeResponse(Long userId, String name, String email, boolean emailVerified) {

    public static UserMeResponse from(User user) {
        return new UserMeResponse(user.getId(), user.getName(), user.getEmail(), user.isEmailVerified());
    }
}
