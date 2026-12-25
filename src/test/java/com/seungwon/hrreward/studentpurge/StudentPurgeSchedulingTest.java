package com.seungwon.hrreward.studentpurge;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 파기 배치 등록: app.student-purge.cron이 "-"이면 등록되지 않는다 (운영 기본값, 테스트 기본값).
// 켜는 것은 이 테스트에서만 — 다른 테스트 중에 진짜 시계로 배치가 돌면 안 된다
class StudentPurgeSchedulingTest {

    @Nested
    @SpringBootTest
    @Import(TestcontainersConfiguration.class)
    @TestPropertySource(properties = "app.student-purge.cron=0 30 3 * * *")
    class WhenTheCronIsSet {

        @Autowired
        private ScheduledTaskHolder scheduledTaskHolder;

        @Test
        void thePurgeJobRunsDailyAt0330() {
            assertThat(purgeTasks(scheduledTaskHolder))
                    .singleElement()
                    .satisfies(task -> assertThat(((CronTask) task.getTask()).getExpression()).isEqualTo("0 30 3 * * *"));
        }
    }

    @Nested
    @SpringBootTest
    @Import(TestcontainersConfiguration.class)
    class WhenTheCronIsDash {

        @Autowired
        private ScheduledTaskHolder scheduledTaskHolder;

        @Test
        void thePurgeJobIsNotScheduled() {
            assertThat(purgeTasks(scheduledTaskHolder)).isEmpty();
        }
    }

    private static List<ScheduledTask> purgeTasks(ScheduledTaskHolder holder) {
        return holder.getScheduledTasks().stream()
                .filter(t -> t.getTask().getRunnable().toString().contains("StudentPurgeJob.scheduledRun"))
                .toList();
    }
}
