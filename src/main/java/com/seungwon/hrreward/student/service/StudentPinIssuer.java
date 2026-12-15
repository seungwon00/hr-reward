package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.IssuedPin;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/**
 * 학원 안에서 겹치지 않는 PIN을 만든다. 이미 쓰는 번호가 나오면 다시 뽑고, MAX_ATTEMPTS번 모두 겹치면 E004.
 * 동시에 같은 번호가 나온 경우는 DB 유니크(store_id, pin_hmac)가 마지막으로 막는다
 */
@Component
@RequiredArgsConstructor
public class StudentPinIssuer {

    static final int MAX_ATTEMPTS = 10;

    private final StudentPinGenerator generator;
    private final StudentPinHasher hasher;

    /**
     * @param hmacTaken 이 학원에서 이미 쓰는 PIN 해시인지
     */
    public IssuedPin issue(Long storeId, int length, Predicate<String> hmacTaken) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String pin = generator.generate(length);
            String hmac = hasher.hash(storeId, pin);
            if (!hmacTaken.test(hmac)) {
                return new IssuedPin(pin, hmac, StudentPinHasher.KEY_VERSION);
            }
        }
        throw new BusinessException(ErrorCode.PIN_GENERATION_FAILED);
    }
}
