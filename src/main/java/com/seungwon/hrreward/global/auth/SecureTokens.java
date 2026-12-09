package com.seungwon.hrreward.global.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

// 추측할 수 없는 토큰 생성과 Redis 저장용 해시. 리프레시 토큰·비밀번호 재설정 토큰이 같이 쓴다
public final class SecureTokens {

    private static final int TOKEN_BYTES = 32; // 256bit
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private SecureTokens() {
    }

    // URL에 그대로 넣을 수 있는 Base64URL(패딩 없음, 43자)
    public static String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // Redis에는 원문 대신 SHA-256 해시를 저장한다 (Redis 유출 시 토큰 재사용 방지)
    public static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
