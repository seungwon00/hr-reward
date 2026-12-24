package com.seungwon.hrreward.guardian.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 원장님께 받은 연결 코드 (하이픈·공백은 무시)
public record LinkRequest(@NotBlank @Size(max = 30) String code) {

    // 코드 원문이 로그·예외 메시지에 찍히지 않게
    @Override
    public String toString() {
        return "LinkRequest[code=****]";
    }
}
