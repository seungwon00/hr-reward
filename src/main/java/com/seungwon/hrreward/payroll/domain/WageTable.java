package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 한 직원에게 적용되는 시급 이력: 매장 기본 시급 + 그 직원 덮어쓰기. 각 행은 effectiveFrom 0시부터 적용된다.
 * 날짜 d의 시급: 그 직원 행 중 d 이전 가장 최근 행 → 값이 있으면 그 값, 없거나 null(덮어쓰기 해제)이면
 * 매장 기본 행 중 d 이전 가장 최근 값. 둘 다 없으면 시급 미설정
 */
public final class WageTable {

    /** wage가 null이면 이 날부터 매장 기본을 따른다 (직원 행에서만) */
    public record Entry(LocalDate effectiveFrom, BigDecimal wage) {
    }

    private final List<Entry> storeDefault;
    private final List<Entry> memberOverrides;

    public WageTable(List<Entry> storeDefault, List<Entry> memberOverrides) {
        if (storeDefault.stream().anyMatch(e -> e.wage() == null)) {
            throw new IllegalArgumentException("매장 기본 시급은 비워 둘 수 없다");
        }
        this.storeDefault = sortedLatestFirst(storeDefault);
        this.memberOverrides = sortedLatestFirst(memberOverrides);
    }

    public static WageTable storeDefault(LocalDate effectiveFrom, long wage) {
        return new WageTable(List.of(new Entry(effectiveFrom, BigDecimal.valueOf(wage))), List.of());
    }

    public Optional<BigDecimal> rateOn(LocalDate day) {
        Optional<Entry> override = latestOn(memberOverrides, day);
        if (override.isPresent() && override.get().wage() != null) {
            return Optional.of(override.get().wage());
        }
        return latestOn(storeDefault, day).map(Entry::wage);
    }

    private static Optional<Entry> latestOn(List<Entry> entries, LocalDate day) {
        return entries.stream().filter(e -> !e.effectiveFrom().isAfter(day)).findFirst();
    }

    private static List<Entry> sortedLatestFirst(List<Entry> entries) {
        return entries.stream().sorted(Comparator.comparing(Entry::effectiveFrom).reversed()).toList();
    }
}
