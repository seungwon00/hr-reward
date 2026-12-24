package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.domain.StudentLinkCode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 원장·실장의 학생 상세 "보호자": 연결된 보호자(이름·이메일·연결 시각, 모르는 연결은 원장이 해제)와
 * 아직 쓰지 않은 연결 코드 (원문은 없다)
 * @param activeCode 쓰지도 폐기하지도 않은 코드. 없으면 null
 */
public record StudentGuardiansResponse(List<Guardian> guardians, ActiveCode activeCode) {

    public record Guardian(Long linkId, String name, String email, LocalDateTime linkedAt) {

        public static Guardian from(GuardianLink link) {
            return new Guardian(link.getId(), link.getUser().getName(), link.getUser().getEmail(), link.getLinkedAt());
        }
    }

    public record ActiveCode(LocalDateTime createdAt, LocalDateTime expiresAt, boolean expired) {

        public static ActiveCode of(StudentLinkCode code, LocalDateTime now) {
            return code == null ? null : new ActiveCode(code.getCreatedAt(), code.getExpiresAt(), !code.isUsable(now));
        }
    }
}
