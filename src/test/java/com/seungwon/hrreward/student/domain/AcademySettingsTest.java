package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AcademySettingsTest {

    @Test
    void sixDigitPinIsRecommendedOverFiftyActiveStudentsWithFourDigitPins() {
        AcademySettings settings = AcademySettings.defaults(1L);

        assertThat(settings.recommendsSixDigitPin(50)).isFalse();
        assertThat(settings.recommendsSixDigitPin(51)).isTrue();

        settings.change(5, 5, 6, true, 365);
        assertThat(settings.recommendsSixDigitPin(51)).isFalse();
    }

    @Test
    void pinLengthMustBeFourOrSix() {
        assertThatThrownBy(() -> AcademySettings.defaults(1L).change(5, 5, 5, true, 365))
                .isInstanceOf(BusinessException.class);
    }
}
