package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 보호자 서면 동의 수령 기록. received는 "서면 동의서를 받았습니다" 확인 체크 (필수)
 */
public record PaperConsentRequest(
        @AssertTrue(message = "보호자 서면 동의서를 받았는지 확인해 주세요.")
        boolean received,

        @NotBlank @Size(max = 50)
        String guardianName,

        // 동의서 보관 위치 등 (선택)
        @Size(max = 200)
        String evidenceNote
) {
}
