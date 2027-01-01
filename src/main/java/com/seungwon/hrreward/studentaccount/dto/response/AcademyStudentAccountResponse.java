package com.seungwon.hrreward.studentaccount.dto.response;

import com.seungwon.hrreward.studentaccount.domain.StudentAccountLinkCode;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.domain.UserStatus;

import java.time.LocalDateTime;

// 원장·실장 화면: 학생 계정(없으면 null)과 쓰지 않은 학생 연결 코드(원문 없음, 없으면 null)
public record AcademyStudentAccountResponse(Account account, ActiveCode activeCode) {

    public record Account(String loginId, ChildOrigin origin, UserStatus status, LocalDateTime createdAt) {

        public static Account from(User user) {
            return user == null ? null
                    : new Account(user.getLoginId(), user.getChildOrigin(), user.getStatus(), user.getCreatedAt());
        }
    }

    public record ActiveCode(LocalDateTime expiresAt, boolean expired) {

        public static ActiveCode of(StudentAccountLinkCode code, LocalDateTime now) {
            return code == null ? null : new ActiveCode(code.getExpiresAt(), !code.isUsable(now));
        }
    }
}
