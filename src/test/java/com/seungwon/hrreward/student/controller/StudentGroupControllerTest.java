package com.seungwon.hrreward.student.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.student.AcademyApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 소속 반 (설계 academy.md 15.3): 수업 반과 별개. 원장·실장만, 열린 반끼리 이름 중복 금지, 닫으면 학생은 소속 없음
class StudentGroupControllerTest extends AcademyApiTestSupport {

    @Test
    void createRenameAndListInOrder() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long elementary = createGroup(storeId, owner, "초등부");
        createGroup(storeId, owner, "중등부");

        patchAs(owner, groupsUrl(storeId) + "/" + elementary, "{\"name\":\"초등 1관\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("초등 1관"));

        getAs(owner, groupsUrl(storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("초등 1관", "중등부")))
                .andExpect(jsonPath("$[0].studentCount").value(0));
    }

    @Test
    void openGroupNamesMustBeUniqueButAClosedNameCanBeReused() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long first = createGroup(storeId, owner, "초등부");

        postAs(owner, groupsUrl(storeId), "{\"name\":\" 초등부 \"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E022"));

        postAs(owner, groupsUrl(storeId) + "/" + first + "/close").andExpect(status().isNoContent());
        postAs(owner, groupsUrl(storeId), "{\"name\":\"초등부\"}").andExpect(status().isCreated());
        // 닫은 반은 목록에 없고 다시 바꿀 수 없다
        getAs(owner, groupsUrl(storeId)).andExpect(jsonPath("$", hasSize(1)));
        patchAs(owner, groupsUrl(storeId) + "/" + first, "{\"name\":\"옛 초등부\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E023"));
    }

    @Test
    void reorderTakesEveryOpenGroupOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long a = createGroup(storeId, owner, "초등부");
        Long b = createGroup(storeId, owner, "중등부");
        Long c = createGroup(storeId, owner, "고등부");

        putAs(owner, groupsUrl(storeId) + "/order", "{\"groupIds\":[" + c + "," + a + "," + b + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("고등부", "초등부", "중등부")));
        // 빠진 반이 있으면 거절
        putAs(owner, groupsUrl(storeId) + "/order", "{\"groupIds\":[" + a + "," + b + "]}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E021"));
    }

    @Test
    void closingAGroupLeavesItsStudentsWithoutAGroup() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long groupId = createGroup(storeId, owner, "초등부");
        Long studentId = registerInGroup(storeId, owner, "김민수", groupId);

        getAs(owner, groupsUrl(storeId)).andExpect(jsonPath("$[0].studentCount").value(1));
        postAs(owner, groupsUrl(storeId) + "/" + groupId + "/close").andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForObject("SELECT group_id FROM students WHERE id = ?", Long.class, studentId))
                .isNull();
        getAs(owner, studentsUrl(storeId) + "/" + studentId).andExpect(jsonPath("$.student.group").doesNotExist());
    }

    @Test
    void groupsOfAnotherAcademyAreHidden() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        Long otherGroup = createGroup(otherStore, otherOwner, "남의 반");

        patchAs(owner, groupsUrl(storeId) + "/" + otherGroup, "{\"name\":\"가져오기\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E021"));
        postAs(owner, groupsUrl(storeId) + "/" + otherGroup + "/close").andExpect(status().isNotFound());
        // 다른 학원의 소속 반으로 학생을 넣을 수 없다
        postAs(owner, studentsUrl(storeId), studentInGroupJson("김민수", otherGroup))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E021"));
        // 남의 학원 목록은 볼 수 없다
        getAs(owner, groupsUrl(otherStore)).andExpect(status().isForbidden());
    }

    @Test
    void onlyOwnersAndManagersManageGroups() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);

        postAs(manager, groupsUrl(storeId), "{\"name\":\"초등부\"}").andExpect(status().isCreated());
        getAs(teacher, groupsUrl(storeId)).andExpect(status().isForbidden());
        postAs(teacher, groupsUrl(storeId), "{\"name\":\"중등부\"}").andExpect(status().isForbidden());
    }

    private Long createGroup(Long storeId, Long managerId, String name) throws Exception {
        String body = postAs(managerId, groupsUrl(storeId), "{\"name\":\"" + name + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.groupId")).longValue();
    }

    private Long registerInGroup(Long storeId, Long managerId, String name, Long groupId) throws Exception {
        String body = postAs(managerId, studentsUrl(storeId), studentInGroupJson(name, groupId))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.student.studentId")).longValue();
    }

    private static String studentInGroupJson(String name, Long groupId) {
        return """
                {"name":"%s","grade":"E3","groupId":%d,
                 "consent":{"received":true,"guardianName":"김보호"}}
                """.formatted(name, groupId);
    }

    private static String groupsUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/student-groups";
    }
}
