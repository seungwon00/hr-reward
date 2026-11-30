package com.seungwon.hrreward.store.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StoreJoinRequest(
        @NotBlank @Size(max = 16)
        String code
) {
}
