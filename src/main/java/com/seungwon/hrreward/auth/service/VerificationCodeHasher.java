package com.seungwon.hrreward.auth.service;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 이메일 인증 코드(6자리) 생성과 저장용 해시.
 * 코드는 10^6가지뿐이라 평문 SHA-256이면 Redis가 유출됐을 때 바로 역산된다.
 * 서버 비밀키(VERIFICATION_CODE_SECRET)로 HMAC-SHA256을 만들어, 키 없이는 역산할 수 없게 한다.
 * 키는 JWT 키와 분리한다 (한 키가 새도 다른 용도는 안전)
 */
@Component
@EnableConfigurationProperties(VerificationCodeHasher.Properties.class)
public class VerificationCodeHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final int MIN_KEY_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKeySpec key;

    public VerificationCodeHasher(Properties properties) {
        byte[] decoded = Base64.getDecoder().decode(properties.codeSecret());
        if (decoded.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("VERIFICATION_CODE_SECRET must decode to at least 32 bytes");
        }
        this.key = new SecretKeySpec(decoded, ALGORITHM);
    }

    public static String generateCode() {
        return "%06d".formatted(SECURE_RANDOM.nextInt(1_000_000));
    }

    // 같은 코드라도 사용자마다 해시가 다르게 userId를 함께 넣는다
    public String hash(Long userId, String code) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] digest = mac.doFinal((userId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 not available", e);
        }
    }

    // Base64 인코딩된 키 (디코딩 후 32바이트 이상). 기본값 없음: 미설정 시 기동 실패
    @Validated
    @ConfigurationProperties("app.verification")
    public record Properties(@NotBlank String codeSecret) {
    }
}
