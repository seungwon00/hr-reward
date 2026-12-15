package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.IssuedPin;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentPinIssuerTest {

    // 테스트 전용 더미 키 (32바이트 이상)
    private static final String SECRET = "aHItcmV3YXJkLXRlc3Qtb25seS1zdHVkZW50LXBpbi1zZWNyZXQtbm90LXByb2Q=";
    private final StudentPinHasher hasher = new StudentPinHasher(new StudentPinHasher.Properties(SECRET));

    @Test
    void drawsAgainWhenThePinIsAlreadyUsedInTheAcademy() {
        // 처음 뽑은 5821은 이미 쓰는 번호 → 다시 뽑은 3907
        StudentPinIssuer issuer = new StudentPinIssuer(
                new StudentPinGenerator(StudentPinGeneratorTest.scripted(5, 8, 2, 1, 3, 9, 0, 7)), hasher);
        String taken = hasher.hash(1L, "5821");

        IssuedPin pin = issuer.issue(1L, 4, taken::equals);

        assertThat(pin.pin()).isEqualTo("3907");
        assertThat(pin.hmac()).isEqualTo(hasher.hash(1L, "3907")).hasSize(64);
        assertThat(pin.keyVersion()).isEqualTo(StudentPinHasher.KEY_VERSION);
    }

    @Test
    void failsWithE004WhenEveryDrawIsTaken() {
        StudentPinIssuer issuer = new StudentPinIssuer(new StudentPinGenerator(), hasher);
        Set<String> tried = new HashSet<>();

        assertThatThrownBy(() -> issuer.issue(1L, 4, hmac -> tried.add(hmac) || true))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PIN_GENERATION_FAILED);
        assertThat(tried).hasSizeLessThanOrEqualTo(StudentPinIssuer.MAX_ATTEMPTS);
    }

    @Test
    void hmacDependsOnTheAcademyAndTheKey() {
        assertThat(hasher.hash(1L, "5821")).isEqualTo(hasher.hash(1L, "5821"));
        assertThat(hasher.hash(1L, "5821")).isNotEqualTo(hasher.hash(2L, "5821"));
        StudentPinHasher otherKey = new StudentPinHasher(new StudentPinHasher.Properties(
                "b3RoZXItdGVzdC1vbmx5LXN0dWRlbnQtcGluLXNlY3JldC1ub3QtcHJvZA=="));
        assertThat(otherKey.hash(1L, "5821")).isNotEqualTo(hasher.hash(1L, "5821"));
    }

    @Test
    void shortKeyIsRejected() {
        assertThatThrownBy(() -> new StudentPinHasher(new StudentPinHasher.Properties("c2hvcnQ=")))
                .isInstanceOf(IllegalStateException.class);
    }
}
