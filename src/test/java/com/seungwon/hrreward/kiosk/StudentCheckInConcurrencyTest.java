package com.seungwon.hrreward.kiosk;

import org.junit.jupiter.api.RepeatedTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

// 같은 학생이 두 태블릿에서 동시에 등원을 확정해도 열린 방문은 1개 (학생 행 락 + open_student_id 유니크)
class StudentCheckInConcurrencyTest extends KioskApiTestSupport {

    @RepeatedTest(3)
    void twoTabletsCheckingInTheSameStudentAtOnceLeaveOneOpenVisit() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String tabletA = pairedDevice(storeId, owner);
        String tabletB = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        String confirmA = lookupOk(tabletA, pupil.pin());
        String confirmB = lookupOk(tabletB, pupil.pin());

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (Callable<Integer> call : List.<Callable<Integer>>of(
                    () -> confirmAfter(start, tabletA, confirmA),
                    () -> confirmAfter(start, tabletB, confirmB))) {
                results.add(pool.submit(call));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }

            // 하나는 등원, 하나는 "방금 등원했어요"(409 D007)
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(openVisits(pupil.studentId())).isEqualTo(1);
        assertThat(visits(pupil.studentId())).isEqualTo(1);
    }

    private int confirmAfter(CountDownLatch start, String token, String confirmId) throws Exception {
        start.await();
        return confirm(token, confirmId).andReturn().getResponse().getStatus();
    }
}
