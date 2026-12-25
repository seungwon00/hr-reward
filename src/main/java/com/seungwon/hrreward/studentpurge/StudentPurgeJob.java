package com.seungwon.hrreward.studentpurge;

import com.seungwon.hrreward.student.repository.PurgeTarget;
import com.seungwon.hrreward.student.service.StudentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 학생 파기 배치 (결정 21). 파기 예정일(purge_after)이 오늘(앱 Clock, Asia/Seoul)보다 앞인 학생을 지운다:
 * 퇴원 보관 기간이 끝났거나 동의 철회(유예 포함)가 끝난 학생. 파기 예정일 당일까지는 남는다.
 * cron은 {@code app.student-purge.cron}. 운영 기본값 "-"(꺼짐) — 학원법 장부 보존 의무를 확인한 뒤 켠다(14장).
 * 한 학생이 실패해도 나머지는 계속하고, 실패한 학생은 다음 실행 때 다시 대상이 된다.
 * 로그에는 건수와 학원 id만 남긴다 (학생 이름·id, 예외 메시지는 남기지 않는다: 메시지에 SQL 값이 섞일 수 있다)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StudentPurgeJob {

    private final StudentService studentService;
    private final StudentPurgeService purgeService;
    private final Clock clock;

    @Scheduled(cron = "${app.student-purge.cron}", zone = "Asia/Seoul")
    public void scheduledRun() {
        run();
    }

    public Result run() {
        LocalDate today = LocalDate.now(clock);
        List<PurgeTarget> targets = studentService.findPurgeTargets(today);
        Map<Long, StoreCount> byStore = new TreeMap<>();
        int purged = 0;
        int skipped = 0;
        int failed = 0;
        for (PurgeTarget target : targets) {
            StoreCount count = byStore.computeIfAbsent(target.storeId(), id -> new StoreCount());
            try {
                if (purgeService.purge(target.studentId(), today)) {
                    purged++;
                    count.purged++;
                } else {
                    skipped++;
                }
            } catch (RuntimeException e) {
                failed++;
                count.failed++;
                log.warn("student purge failed: store={} error={}", target.storeId(), e.getClass().getSimpleName());
            }
        }
        byStore.forEach((storeId, count) ->
                log.info("student purge: store={} purged={} failed={}", storeId, count.purged, count.failed));
        log.info("student purge: targets={} purged={} skipped={} failed={}", targets.size(), purged, skipped, failed);
        return new Result(targets.size(), purged, skipped, failed);
    }

    /** 한 번 실행한 결과 (건수만) */
    public record Result(int targets, int purged, int skipped, int failed) {
    }

    private static final class StoreCount {
        private int purged;
        private int failed;
    }
}
