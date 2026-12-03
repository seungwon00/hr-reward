package com.seungwon.hrreward.coupon.domain;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * 쿠폰 코드: 헷갈리는 문자(0/O, 1/I/L)를 뺀 31자 중 10자. 31^10 ≈ 8 × 10^14라 추측하기 어렵다.
 * 화면에는 5자씩 끊어 보여 주고(ABCDE-23456), 입력은 하이픈·공백·대소문자를 무시한다. 나중에 같은 문자열로 QR을 그린다.
 */
public final class CouponCode {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final int LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private CouponCode() {
    }

    public static String random() {
        char[] code = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            code[i] = ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length()));
        }
        return new String(code);
    }

    /** 사용자가 입력한 코드를 저장 형식으로. 하이픈·공백 제거, 대문자 */
    public static String normalize(String input) {
        return input.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }
}
