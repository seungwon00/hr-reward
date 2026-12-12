package com.seungwon.hrreward.auth.service;

import com.seungwon.hrreward.global.auth.SecureTokens;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VerificationCodeHasherTest {

    private static VerificationCodeHasher hasher(String rawKey) {
        String encoded = Base64.getEncoder().encodeToString(rawKey.getBytes(StandardCharsets.UTF_8));
        return new VerificationCodeHasher(new VerificationCodeHasher.Properties(encoded));
    }

    private final VerificationCodeHasher hasher = hasher("first-test-key-that-is-at-least-32-bytes");

    @Test
    void sameInputGivesSameHash() {
        assertThat(hasher.hash(1L, "123456")).isEqualTo(hasher.hash(1L, "123456")).hasSize(64);
    }

    @Test
    void hashIsNotPlainSha256() {
        assertThat(hasher.hash(1L, "123456"))
                .isNotEqualTo(SecureTokens.sha256("1:123456"))
                .isNotEqualTo(SecureTokens.sha256("123456"));
    }

    @Test
    void hashDependsOnKeyUserAndCode() {
        VerificationCodeHasher other = hasher("second-test-key-that-is-at-least-32-bytes");

        assertThat(other.hash(1L, "123456")).isNotEqualTo(hasher.hash(1L, "123456"));
        assertThat(hasher.hash(2L, "123456")).isNotEqualTo(hasher.hash(1L, "123456"));
        assertThat(hasher.hash(1L, "123457")).isNotEqualTo(hasher.hash(1L, "123456"));
    }

    @Test
    void shortKeyFailsStartup() {
        assertThatThrownBy(() -> hasher("too-short-key"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("VERIFICATION_CODE_SECRET");
    }

    @Test
    void generatedCodeIsSixDigits() {
        for (int i = 0; i < 100; i++) {
            assertThat(VerificationCodeHasher.generateCode()).matches("\\d{6}");
        }
    }
}
