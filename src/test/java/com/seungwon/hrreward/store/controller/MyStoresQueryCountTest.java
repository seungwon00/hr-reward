package com.seungwon.hrreward.store.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// GET /me/stores의 인원 수 집계가 매장마다 조회(N+1)하지 않고 쿼리 수가 매장 수와 무관한지 검증
class MyStoresQueryCountTest extends StoreApiTestSupport {

    // 소속 매장 조회(join fetch store) 1 + 매장·상태별 GROUP BY 집계 1 + 직원별 사용 가능 쿠폰 GROUP BY 1
    private static final long EXPECTED_QUERIES = 3;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void enableStatistics() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
    }

    @Test
    void queryCountDoesNotGrowWithNumberOfStores() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        join(createUser(), issueCode(storeId, owner));

        long oneStore = countQueriesOfMyStores(owner, 1);

        for (int i = 0; i < 4; i++) {
            Long another = createStore(owner);
            addActiveEmployee(another, owner, createUser());
            join(createUser(), issueCode(another, owner));
        }
        long fiveStores = countQueriesOfMyStores(owner, 5);

        assertThat(oneStore).isEqualTo(EXPECTED_QUERIES);
        assertThat(fiveStores).isEqualTo(EXPECTED_QUERIES);
    }

    @Test
    void employeeOnlyStoresSkipCountQuery() throws Exception {
        // 관리 권한이 있는 매장이 없으면 인원 집계 쿼리 자체를 실행하지 않는다 (쿠폰 수 집계 1회만)
        Long owner = createUser();
        Long employee = createUser();
        for (int i = 0; i < 3; i++) {
            addActiveEmployee(createStore(owner), owner, employee);
        }

        assertThat(countQueriesOfMyStores(employee, 3)).isEqualTo(2);
    }

    @Test
    void couponCountsAreAggregatedOnceAcrossStores() throws Exception {
        // 직원이 매장 3곳에서 각각 1·2·3장을 받아도 쿠폰 수는 GROUP BY 한 번으로 센다
        Long employee = createUser();
        for (int coupons = 1; coupons <= 3; coupons++) {
            Long owner = createUser();
            Long storeId = createStore(owner);
            Long memberId = addActiveEmployee(storeId, owner, employee);
            String body = postAs(owner, "/api/v1/stores/" + storeId + "/coupon-templates",
                    "{\"name\":\"음료 1잔 무료\",\"validDays\":7}")
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            Number templateId = JsonPath.read(body, "$.templateId");
            for (int i = 0; i < coupons; i++) {
                postAs(owner, "/api/v1/stores/" + storeId + "/coupons",
                        "{\"templateId\":" + templateId + ",\"memberIds\":[" + memberId + "],\"reason\":\"칭찬\"}")
                        .andExpect(status().isCreated());
            }
        }

        statistics.clear();
        getAs(employee, "/api/v1/me/stores")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].availableCouponCount", containsInAnyOrder(1, 2, 3)));
        // 소속 매장 조회 1 + 쿠폰 수 집계 1 (관리 권한이 없어 인원 집계는 없음)
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    private long countQueriesOfMyStores(Long userId, int expectedStores) throws Exception {
        statistics.clear();
        getAs(userId, "/api/v1/me/stores")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(expectedStores));
        return statistics.getPrepareStatementCount();
    }
}
