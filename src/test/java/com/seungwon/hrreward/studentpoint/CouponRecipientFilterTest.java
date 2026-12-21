package com.seungwon.hrreward.studentpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 지급 내역의 받은 사람 종류 거르기 (recipient=STUDENT|MEMBER, 선택). 학원 포인트·쿠폰의 "쿠폰 사용 처리" 탭이 학생 쿠폰만 본다.
// 강사 쿠폰 2장 + 학생 교환 쿠폰 3장. 오늘은 2027-03-02
class CouponRecipientFilterTest extends StudentPointApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long studentId;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        studentId = registerPupil(storeId, owner, "김민준", classId).studentId();

        Long teacherMemberId = addActiveEmployee(storeId, owner, createUser());
        Long template = ((Number) JsonPath.read(postAs(owner, base(storeId) + "/coupon-templates",
                "{\"name\":\"음료\",\"validDays\":7}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.templateId")).longValue();
        postAs(owner, base(storeId) + "/coupons",
                "{\"templateId\":" + template + ",\"memberIds\":[" + teacherMemberId + "],\"quantity\":2}")
                .andExpect(status().isCreated());

        Long item = exchangeItem(storeId, owner, "과자 1봉", 10);
        postAs(owner, base(storeId) + "/students/" + studentId + "/points/adjust", "{\"amount\":30,\"memo\":\"칭찬\"}")
                .andExpect(status().isOk());
        for (int i = 0; i < 3; i++) {
            postAs(owner, base(storeId) + "/students/" + studentId + "/exchanges", "{\"itemId\":" + item + "}")
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void withoutRecipientEverythingIsListedAsBefore() throws Exception {
        getAs(owner, couponsUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(5)))
                .andExpect(jsonPath("$.totalElements").value(5));
    }

    @Test
    void studentOnlyAndMemberOnlyAreFilteredInTheQuery() throws Exception {
        getAs(owner, couponsUrl() + "?recipient=STUDENT")
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[*].studentId", everyItem(notNullValue())))
                .andExpect(jsonPath("$.items[*].memberId", everyItem(nullValue())));
        getAs(owner, couponsUrl() + "?recipient=MEMBER")
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[*].memberId", everyItem(notNullValue())));

        // 페이지 수도 거른 뒤 기준 (2장씩이면 학생 3장 = 2쪽)
        getAs(owner, couponsUrl() + "?recipient=STUDENT&size=2")
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.totalPages").value(2));
        getAs(owner, couponsUrl() + "?recipient=STUDENT&size=2&page=1")
                .andExpect(jsonPath("$.items", hasSize(1)));

        // 다른 조건과 함께: 사용 가능한 학생 쿠폰 수
        getAs(owner, couponsUrl() + "?recipient=STUDENT&status=AVAILABLE&size=1")
                .andExpect(jsonPath("$.totalElements").value(3));
        getAs(owner, couponsUrl() + "?recipient=MEMBER&studentId=" + studentId)
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void unknownRecipientIsRejectedWith400() throws Exception {
        getAs(owner, couponsUrl() + "?recipient=TEACHER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C002"));
        getAs(owner, couponsUrl() + "?recipient=student")
                .andExpect(status().isBadRequest());
    }

    @Test
    void otherStoresSeeNothingAndTeachersAreForbidden() throws Exception {
        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        getAs(otherOwner, base(otherStore) + "/coupons?recipient=STUDENT")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        getAs(otherOwner, couponsUrl() + "?recipient=STUDENT").andExpect(status().isForbidden());

        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);
        getAs(teacher, couponsUrl() + "?recipient=STUDENT").andExpect(status().isForbidden());
    }

    private String couponsUrl() {
        return base(storeId) + "/coupons";
    }
}
