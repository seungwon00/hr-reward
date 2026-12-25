package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.AcademyApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학원 API 권한 (설계 4.5): 학생·반 관리는 MANAGER 이상, 강사는 담당 반 조회만, 설정 변경은 OWNER.
// 알바 매장(STORE)에서는 학원 API가 없는 것처럼 404(E008)
class AcademyAuthorizationTest extends AcademyApiTestSupport {

    @Test
    void storeTypeShopsGet404ForAcademyApis() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);

        for (String path : new String[]{"/students", "/students/purge-pending", "/classes", "/classes/mine", "/academy-settings",
                "/academy-consent-form", "/academy-holidays?from=2027-03-01&to=2027-03-31"}) {
            getAs(owner, "/api/v1/stores/" + storeId + path)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("E008"));
        }
        postAs(owner, studentsUrl(storeId), studentJson("김민수", "[]"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E008"));
    }

    @Test
    void teachersCannotManageStudentsOrClasses() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);
        Long studentId = registerStudentId(storeId, owner, "김민수");

        getAs(teacher, studentsUrl(storeId)).andExpect(status().isForbidden());
        getAs(teacher, studentsUrl(storeId) + "/" + studentId).andExpect(status().isForbidden());
        getAs(teacher, studentsUrl(storeId) + "/purge-pending").andExpect(status().isForbidden());
        postAs(teacher, studentsUrl(storeId), studentJson("박서연", "[]")).andExpect(status().isForbidden());
        getAs(teacher, classesUrl(storeId)).andExpect(status().isForbidden());
        postAs(teacher, classesUrl(storeId), "{\"name\":\"A반\"}").andExpect(status().isForbidden());
        getAs(teacher, "/api/v1/stores/" + storeId + "/academy-consent-form").andExpect(status().isForbidden());
        // 담당 반 조회는 된다
        getAs(teacher, classesUrl(storeId) + "/mine").andExpect(status().isOk());
    }

    @Test
    void managersManageStudentsButOnlyTheOwnerChangesSettings() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);
        String settings = """
                {"studentLateGraceMinutes":5,"studentEarlyLeaveGraceMinutes":5,"pinLength":6,
                 "kioskShowPoints":true,"retentionDaysAfterLeave":365}
                """;

        postAs(manager, studentsUrl(storeId), studentJson("김민수", "[]")).andExpect(status().isCreated());
        getAs(manager, "/api/v1/stores/" + storeId + "/academy-settings").andExpect(status().isOk());
        putAs(manager, "/api/v1/stores/" + storeId + "/academy-settings", settings).andExpect(status().isForbidden());
        putAs(owner, "/api/v1/stores/" + storeId + "/academy-settings", settings).andExpect(status().isOk());
    }

    @Test
    void outsidersAreForbidden() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);

        getAs(createUser(), studentsUrl(storeId)).andExpect(status().isForbidden());
    }
}
