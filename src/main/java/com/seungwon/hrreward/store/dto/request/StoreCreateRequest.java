package com.seungwon.hrreward.store.dto.request;

import com.seungwon.hrreward.store.domain.StoreType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record StoreCreateRequest(
        @NotBlank @Size(max = 100)
        String name,

        // 만들 때만 정한다. 비우면 STORE
        StoreType type,

        // 형식만 검사한다. 진위 확인 전이라 중복을 허용한다
        @Pattern(regexp = "^[0-9]{10}$", message = "사업자번호는 하이픈 없이 숫자 10자리여야 합니다.")
        String businessNumber,

        @Size(max = 255)
        String address,

        @Pattern(regexp = "^[0-9]{8,11}$", message = "전화번호는 하이픈 없이 숫자만 입력해야 합니다.")
        String phone
) {

    public StoreType typeOrDefault() {
        return type == null ? StoreType.STORE : type;
    }
}
