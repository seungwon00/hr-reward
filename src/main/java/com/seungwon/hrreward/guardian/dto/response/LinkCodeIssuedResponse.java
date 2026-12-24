package com.seungwon.hrreward.guardian.dto.response;

import java.time.LocalDateTime;

// 발급한 연결 코드 원문 (이 응답에서만 한 번 보여 준다. 서버에는 해시만 남는다)
public record LinkCodeIssuedResponse(String code, LocalDateTime expiresAt) {
}
