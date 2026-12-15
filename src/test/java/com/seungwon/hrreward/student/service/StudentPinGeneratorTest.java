package com.seungwon.hrreward.student.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;

class StudentPinGeneratorTest {

    @ParameterizedTest
    @ValueSource(strings = {"0000", "7777", "1234", "0123", "6789", "4321", "9876", "1212", "3434",
            "000000", "123456", "654321", "121212", "123123", "120120", "777777"})
    void easyPinsAreRejected(String pin) {
        assertThat(StudentPinGenerator.isEasy(pin)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"5821", "9012", "1235", "1122", "2019", "381946", "112233"})
    void ordinaryPinsAreAllowed(String pin) {
        // 9012: 9→0은 연속으로 보지 않는다 (끝에서 넘어가지 않는다)
        assertThat(StudentPinGenerator.isEasy(pin)).isFalse();
    }

    @Test
    void generatesDigitsOfRequestedLength() {
        StudentPinGenerator generator = new StudentPinGenerator();
        for (int i = 0; i < 200; i++) {
            assertThat(generator.generate(4)).matches("[0-9]{4}");
            assertThat(generator.generate(6)).matches("[0-9]{6}");
        }
    }

    @Test
    void drawsAgainWhenTheNumberIsEasy() {
        // 1, 2, 3, 4 (연속) → 버리고 5, 8, 2, 1
        StudentPinGenerator generator = new StudentPinGenerator(scripted(1, 2, 3, 4, 5, 8, 2, 1));

        assertThat(generator.generate(4)).isEqualTo("5821");
    }

    static RandomGenerator scripted(int... digits) {
        return new RandomGenerator() {
            private int i;

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public int nextInt(int bound) {
                return digits[i++ % digits.length];
            }
        };
    }
}
