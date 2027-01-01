package com.seungwon.hrreward.auth.controller;

import com.jayway.jsonpath.JsonPath;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

// 로그인·재발급 응답에 담긴 액세스 토큰의 클레임(JSON 원문)
final class TokenPayloads {

    private TokenPayloads() {
    }

    static String of(String tokenResponseBody) {
        String accessToken = JsonPath.read(tokenResponseBody, "$.accessToken");
        return new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8);
    }
}
