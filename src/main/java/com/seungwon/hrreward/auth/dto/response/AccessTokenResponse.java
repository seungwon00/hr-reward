package com.seungwon.hrreward.auth.dto.response;

import com.seungwon.hrreward.auth.service.IssuedTokens;

// 웹 응답. 리프레시 토큰은 본문에 담지 않고 HttpOnly 쿠키로만 내려준다 (이슈 #13)
public record AccessTokenResponse(
        String accessToken,
        String tokenType,
        long accessTokenExpiresIn // 초 단위
) {

    private static final String BEARER = "Bearer";

    public static AccessTokenResponse from(IssuedTokens tokens) {
        return new AccessTokenResponse(tokens.accessToken(), BEARER, tokens.accessTokenValidity().toSeconds());
    }
}
