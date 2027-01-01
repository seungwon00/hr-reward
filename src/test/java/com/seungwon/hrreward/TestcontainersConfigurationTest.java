package com.seungwon.hrreward;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class TestcontainersConfigurationTest {

    @Test
    void closingAContextLeavesTheSharedContainersRunning() {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(HrRewardApplication.class)
                .sources(TestcontainersConfiguration.class)
                .properties("server.port=0", "spring.main.banner-mode=off")
                .run()) {
            assertThat(context.getBean(JdbcTemplate.class).queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
        }

        assertThat(TestcontainersConfiguration.MYSQL.isRunning()).isTrue();
        assertThat(TestcontainersConfiguration.REDIS.isRunning()).isTrue();
    }
}
