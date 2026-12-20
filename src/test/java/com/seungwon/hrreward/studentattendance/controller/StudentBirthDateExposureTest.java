package com.seungwon.hrreward.studentattendance.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.kiosk.KioskApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 생년월일·만 나이는 원장·실장 학생 API에만 (설계 academy.md 15.2).
// 강사가 받는 응답(오늘 출석 보드·담당 반·학생 달력)과 태블릿 응답에는 없고, 소속 반은 이름만 보인다
class StudentBirthDateExposureTest extends KioskApiTestSupport {

    @Test
    void teachersAndTabletsNeverReceiveBirthDates() throws Exception {
        Long owner = createUser();
        Long teacher = createUser();
        Long storeId = createAcademy(owner);
        Long teacherMemberId = addActiveEmployee(storeId, owner, teacher);
        Long mathId = createTuesdayClass(storeId, owner, "수학", teacherMemberId, "15:00", "16:00");
        Pupil minjun = registerPupil(storeId, owner, "김민준", mathId);
        String groupBody = postAs(owner, "/api/v1/stores/" + storeId + "/student-groups", "{\"name\":\"초등부\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long groupId = ((Number) JsonPath.read(groupBody, "$.groupId")).longValue();
        patchAs(owner, studentsUrl(storeId) + "/" + minjun.studentId(),
                "{\"name\":\"김민준\",\"grade\":\"E3\",\"birthDate\":\"2018-05-01\",\"groupId\":" + groupId + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthDate").value("2018-05-01"))
                .andExpect(jsonPath("$.age").value(8));

        String board = getAs(teacher, "/api/v1/stores/" + storeId + "/student-attendance/today")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions[0].students[0].groupName").value("초등부"))
                .andReturn().getResponse().getContentAsString();
        String mine = getAs(teacher, classesUrl(storeId) + "/mine")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String month = getAs(teacher, studentsUrl(storeId) + "/" + minjun.studentId() + "/attendance?month=2027-03")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String tablet = lookupOk(pairedDevice(storeId, owner), minjun.pin());

        for (String body : new String[]{board, mine, month, tablet}) {
            assertThat(body).doesNotContain("birthDate").doesNotContain("\"age\"").doesNotContain("2018-05-01");
        }
        // 학생 API(생년월일이 있는 응답)는 강사에게 막혀 있다
        getAs(teacher, studentsUrl(storeId)).andExpect(status().isForbidden());
        getAs(teacher, studentsUrl(storeId) + "/" + minjun.studentId()).andExpect(status().isForbidden());
        getAs(teacher, "/api/v1/stores/" + storeId + "/student-groups").andExpect(status().isForbidden());
    }
}
