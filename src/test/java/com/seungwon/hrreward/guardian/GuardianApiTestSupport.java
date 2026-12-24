package com.seungwon.hrreward.guardian;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.studentpoint.StudentPointApiTestSupport;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자 API 통합 테스트 공통: 연결 코드 발급, 코드로 연결, 연결된 보호자 만들기
public abstract class GuardianApiTestSupport extends StudentPointApiTestSupport {

    protected static final String GUARDIAN = "/api/v1/guardian";

    protected ResultActions issueLinkCodeAs(Long managerId, Long storeId, Long studentId) throws Exception {
        return postAs(managerId, studentsUrl(storeId) + "/" + studentId + "/link-codes");
    }

    /** 원장·실장이 발급한 연결 코드 원문 */
    protected String issueLinkCode(Long storeId, Long managerId, Long studentId) throws Exception {
        String body = issueLinkCodeAs(managerId, storeId, studentId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.code");
    }

    protected ResultActions linkWith(Long userId, String code) throws Exception {
        return postAs(userId, GUARDIAN + "/links", "{\"code\":\"" + code + "\"}");
    }

    /** 새 보호자 계정을 만들어 그 학생에 연결한다 */
    protected Long linkedGuardian(Long storeId, Long managerId, Long studentId) throws Exception {
        Long guardian = createUser();
        linkWith(guardian, issueLinkCode(storeId, managerId, studentId)).andExpect(status().isCreated());
        return guardian;
    }

    protected static String childUrl(Long studentId) {
        return GUARDIAN + "/children/" + studentId;
    }

    protected static String guardiansUrl(Long storeId, Long studentId) {
        return studentsUrl(storeId) + "/" + studentId + "/guardians";
    }
}
