package com.seungwon.hrreward.kiosk.domain;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * 태블릿 연결 코드: 헷갈리는 문자(0/O, 1/I/L)를 뺀 31자 중 8자 (31^8 ≈ 8.5 × 10^11). 10분, 1회용, 해시로 저장.
 * 태블릿에서 원장 화면을 보고 손으로 입력하므로 짧게 두고, 추측은 만료·1회용·IP별 실패 제한으로 막는다
 */
public final class PairingCode {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final int LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PairingCode() {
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
        return input.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }
}
