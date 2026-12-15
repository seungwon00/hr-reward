package com.seungwon.hrreward.student.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/**
 * 학생 PIN 무작위 생성. 원장이 고르지 않는다 ("이미 쓰는 번호" 응답이 다른 학생 PIN을 알려 주기 때문, 설계 7.1).
 * 남이 쉽게 짐작하는 번호(같은 숫자 반복, 1234·4321 같은 연속, 1212·123123 같은 반복 묶음)는 뽑지 않는다
 */
@Component
public class StudentPinGenerator {

    private final RandomGenerator random;

    public StudentPinGenerator() {
        this(new SecureRandom());
    }

    StudentPinGenerator(RandomGenerator random) {
        this.random = random;
    }

    public String generate(int length) {
        while (true) {
            StringBuilder pin = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                pin.append((char) ('0' + random.nextInt(10)));
            }
            if (!isEasy(pin.toString())) {
                return pin.toString();
            }
        }
    }

    static boolean isEasy(String pin) {
        return isOneDigit(pin) || isStep(pin, 1) || isStep(pin, -1) || isRepeatedChunk(pin);
    }

    private static boolean isOneDigit(String pin) {
        return pin.chars().distinct().count() == 1;
    }

    // 0123, 2345 / 9876, 6543 (끝에서 넘어가지 않는다)
    private static boolean isStep(String pin, int step) {
        for (int i = 1; i < pin.length(); i++) {
            if (pin.charAt(i) - pin.charAt(i - 1) != step) {
                return false;
            }
        }
        return true;
    }

    // 1212, 3434 / 121212, 123123
    private static boolean isRepeatedChunk(String pin) {
        for (int size = 1; size <= pin.length() / 2; size++) {
            if (pin.length() % size == 0 && pin.substring(0, size).repeat(pin.length() / size).equals(pin)) {
                return true;
            }
        }
        return false;
    }
}
