package com.seungwon.hrreward.guardian.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 화면에 보여 준 동의서 문안 버전. 지금 버전이 아니면 N003 (그 사이 문안이 바뀌었다)
public record GuardianConsentRequest(@NotBlank @Size(max = 20) String consentVersion) {
}
