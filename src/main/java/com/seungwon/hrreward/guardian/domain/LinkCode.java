package com.seungwon.hrreward.guardian.domain;

import com.seungwon.hrreward.global.auth.SecureTokens;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * 보호자 연결 코드: 헷갈리는 문자(0/O, 1/I/L)를 뺀 31자 중 10자 (31^10 ≈ 8.2 × 10^14, 약 49비트).
 * 7일, 1회용, SHA-256만 저장한다. 원문은 발급 응답에만 있고 로그에 남기지 않는다 (설계 7.3)
 */
public final class LinkCode {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final int LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private LinkCode() {
    }

    public static String random() {
        char[] code = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            code[i] = ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length()));
        }
        return new String(code);
    }

    /** 입력값을 저장 형식으로: 하이픈·공백 제거, 대문자 */
    public static String normalize(String input) {
        return input == null ? "" : input.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    /** 정규화한 코드가 형식에 맞는가 (길이·문자). 맞지 않으면 DB를 보지 않고 실패 */
    public static boolean isWellFormed(String normalized) {
        return normalized.length() == LENGTH && normalized.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0);
    }

    public static String hash(String normalized) {
        return SecureTokens.sha256(normalized);
    }
}
