package com.seungwon.hrreward.closing.controller;

import com.seungwon.hrreward.attendance.CorrectionApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 근태 마감과 출퇴근 기록 수정: 대기 요청이 있으면 마감을 막고, 스냅샷은 반영된 시각으로 만든다
class ClosingCorrectionTest extends CorrectionApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long memberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        memberId = addActiveEmployee(storeId, owner, employee);
    }

    @Test
    void pendingRequestsBlockClosingInBothMonthsOfTheRequest() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long late = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        // 1/31 밤 일정 외 근무 (1월 귀속)를 2/1 00:10 출근으로 고치면 2월 귀속이 된다
        Long night = punch(employee, storeId, "2030-01-31T22:00:00", "2030-02-01T01:00:00");
        now("2030-02-05T12:00:00");

        Long sameMonth = requestIdOf(correct(employee, storeId, late, "2030-01-07T09:00:00", "2030-01-07T18:00:00",
                "WRONG_TIME"));
        Long crossMonth = requestIdOf(correct(employee, storeId, night, "2030-02-01T00:10:00", "2030-02-01T01:00:00"));

        month("2030-01")
                .andExpect(jsonPath("$.pendingCorrectionCount").value(2))
                .andExpect(jsonPath("$.closable").value(false));
        month("2030-02").andExpect(jsonPath("$.pendingCorrectionCount").value(1));
        close("2030-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K007"));

        approve(owner, storeId, sameMonth).andExpect(status().isOk());
        reject(owner, storeId, crossMonth).andExpect(status().isOk());

        month("2030-01")
                .andExpect(jsonPath("$.pendingCorrectionCount").value(0))
                .andExpect(jsonPath("$.closable").value(true));
        // 스냅샷은 반영된 시각 기준: 지각 0회, 09:00~18:00(휴게 60) 480분 + 밤 3시간 180분
        close("2030-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summaries[0].lateCount").value(0))
                .andExpect(jsonPath("$.summaries[0].workMinutes").value(660))
                .andExpect(jsonPath("$.corrections.length()").value(0));
    }

    @Test
    void closingScreenListsCorrectedRecordsWithOriginalAndReason() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        punch(employee, storeId, "2030-01-09T10:00:00", "2030-01-09T12:00:00");
        now("2030-02-05T12:00:00");

        correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00", "WRONG_TIME")
                .andExpect(jsonPath("$.result").value("APPLIED"));
        add(owner, storeId, memberId, schedule, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isCreated());

        // 수정하지 않은 1/9 기록은 목록에 없다
        month("2030-01")
                .andExpect(jsonPath("$.corrections.length()").value(2))
                .andExpect(jsonPath("$.corrections[0].attendanceId").value(record))
                .andExpect(jsonPath("$.corrections[0].attributedDate").value("2030-01-07"))
                .andExpect(jsonPath("$.corrections[0].originalClockInAt").value("2030-01-07T09:10:00"))
                .andExpect(jsonPath("$.corrections[0].clockInAt").value("2030-01-07T09:00:00"))
                .andExpect(jsonPath("$.corrections[0].reasonCode").value("WRONG_TIME"))
                .andExpect(jsonPath("$.corrections[0].correctedByRole").value("EMPLOYEE"))
                .andExpect(jsonPath("$.corrections[1].source").value("MANUAL"))
                .andExpect(jsonPath("$.corrections[1].originalClockInAt").value((Object) null))
                .andExpect(jsonPath("$.corrections[1].correctedByRole").value("OWNER"))
                .andExpect(jsonPath("$.summaries[0].lateCount").value(0));

        // 되돌리면 목록에서 빠지고 판정도 원래대로
        revert(owner, storeId, record).andExpect(status().isOk());
        month("2030-01")
                .andExpect(jsonPath("$.corrections.length()").value(1))
                .andExpect(jsonPath("$.summaries[0].lateCount").value(1));
    }

    private ResultActions month(String yearMonth) throws Exception {
        return getAs(owner, closingsUrl(storeId) + "/" + yearMonth).andExpect(status().isOk());
    }

    private ResultActions close(String yearMonth) throws Exception {
        return postAs(owner, closingsUrl(storeId), "{\"yearMonth\":\"" + yearMonth + "\"}");
    }
}
