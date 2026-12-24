package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.payroll.repository.PublicHolidayRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class PublicHolidayServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final PublicHolidayRepository repository = mock(PublicHolidayRepository.class);

    private PublicHolidayService serviceOn(String date) {
        Clock clock = Clock.fixed(LocalDate.parse(date).atStartOfDay(SEOUL).toInstant(), SEOUL);
        return new PublicHolidayService(repository, clock);
    }

    @Test
    void warnsFromNovemberWhenNextYearHasNoHolidays(CapturedOutput output) {
        when(repository.countByHolidayDateBetween(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31)))
                .thenReturn(0L);

        PublicHolidayService service = serviceOn("2027-11-01");
        assertThat(service.isNextYearMissing()).isTrue();
        service.warnIfNextYearMissing();

        assertThat(output).contains("2028년 관공서 공휴일 데이터가 없습니다");
    }

    @Test
    void staysQuietBeforeNovemberOrWhenNextYearIsFilled(CapturedOutput output) {
        when(repository.countByHolidayDateBetween(any(), any())).thenReturn(0L);
        PublicHolidayService october = serviceOn("2027-10-31");
        assertThat(october.isNextYearMissing()).isFalse();
        october.warnIfNextYearMissing();

        when(repository.countByHolidayDateBetween(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31)))
                .thenReturn(24L);
        PublicHolidayService december = serviceOn("2026-12-24");
        assertThat(december.isNextYearMissing()).isFalse();
        december.warnIfNextYearMissing();

        assertThat(output).doesNotContain("공휴일 데이터가 없습니다");
    }
}
