package com.seungwon.hrreward.student.service;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 학생 PIN 저장용 해시: HMAC-SHA256(STUDENT_PIN_SECRET, "storeId:PIN").
 * bcrypt가 아닌 이유: PIN이 학생을 찾는 키라 "이 PIN이 누구 것인지"를 바로 찾아야 한다(학생 수만큼 비교 불가).
 * 4~6자리라 키 없는 해시는 DB만 새도 바로 역산되므로 DB 밖의 비밀키를 쓴다 (설계 7.1).
 * 키를 바꿀 때는 KEY_VERSION을 올리고, 이전 버전 PIN은 재발급한다
 */
@Component
@EnableConfigurationProperties(StudentPinHasher.Properties.class)
public class StudentPinHasher {

    public static final int KEY_VERSION = 1;

    private static final String ALGORITHM = "HmacSHA256";
    private static final int MIN_KEY_BYTES = 32;

    private final SecretKeySpec key;

    public StudentPinHasher(Properties properties) {
        byte[] decoded = Base64.getDecoder().decode(properties.pinSecret());
        if (decoded.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("STUDENT_PIN_SECRET must decode to at least 32 bytes");
        }
        this.key = new SecretKeySpec(decoded, ALGORITHM);
    }

    // 같은 PIN이라도 학원마다 해시가 다르게 storeId를 함께 넣는다
    public String hash(Long storeId, String pin) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] digest = mac.doFinal((storeId + ":" + pin).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 not available", e);
        }
    }

    // Base64 인코딩된 키 (디코딩 후 32바이트 이상). 기본값 없음: 미설정 시 기동 실패
    @Validated
    @ConfigurationProperties("app.student")
    public record Properties(@NotBlank String pinSecret) {
    }
}
