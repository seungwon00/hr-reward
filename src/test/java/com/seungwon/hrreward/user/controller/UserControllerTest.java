package com.seungwon.hrreward.user.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerTest extends StoreApiTestSupport {

    private static final String ME = "/api/v1/users/me";

    @Test
    void returnsLoggedInUser() throws Exception {
        Long userId = createUser();
        String email = jdbcTemplate.queryForObject("SELECT email FROM users WHERE id = ?", String.class, userId);

        getAs(userId, ME)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId))
                .andExpect(jsonPath("$.name").isString())
                .andExpect(jsonPath("$.email").value(email))
                // 비밀번호 해시·휴대폰 번호는 내려주지 않는다
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get(ME))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("C004"));
    }

    @Test
    void withdrawnUserIsNotFound() throws Exception {
        Long userId = createUser();
        jdbcTemplate.update("UPDATE users SET status = 'WITHDRAWN' WHERE id = ?", userId);

        getAs(userId, ME)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("U003"));
    }
}
