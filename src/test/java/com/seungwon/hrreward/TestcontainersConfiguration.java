package com.seungwon.hrreward;

import com.seungwon.hrreward.global.mail.RecordingEmailSender;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.util.UUID;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    // 모든 테스트 컨텍스트가 MySQL·Redis 한 쌍을 공유한다 (컨텍스트마다 만들면 전체 테스트에서 24개가 뜬다).
    // 컨테이너를 빈으로 두면 Spring Boot가 컨텍스트를 닫을 때 멈추므로, 빈으로는 접속 정보(ConnectionDetails)만 준다.
    // 컨테이너는 JVM이 끝날 때 Testcontainers(Ryuk)가 정리한다 (TestcontainersConfigurationTest가 확인).
    // 테스트 간 격리는 각 테스트의 정리(@AfterEach DELETE·flushAll, @Transactional 롤백)가 맡는다.
    public static final MySQLContainer MYSQL = new MySQLContainer(DockerImageName.parse("mysql:8.4"))
            // 캐시된 컨텍스트마다 커넥션 풀(기본 10)을 잡으므로 기본값 151로는 여유가 없다
            .withCommand("--max_connections=500");

    private static final String REDIS_PASSWORD = UUID.randomUUID().toString();

    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379)
            .withCommand("redis-server", "--requirepass", REDIS_PASSWORD);

    static {
        Startables.deepStart(MYSQL, REDIS).join();
    }

    @Bean
    JdbcConnectionDetails mysqlConnectionDetails() {
        return new JdbcConnectionDetails() {
            @Override
            public String getUsername() {
                return MYSQL.getUsername();
            }

            @Override
            public String getPassword() {
                return MYSQL.getPassword();
            }

            @Override
            public String getJdbcUrl() {
                return MYSQL.getJdbcUrl();
            }
        };
    }

    @Bean
    DataRedisConnectionDetails redisConnectionDetails() {
        return new DataRedisConnectionDetails() {
            @Override
            public String getPassword() {
                return REDIS_PASSWORD;
            }

            @Override
            public Standalone getStandalone() {
                return Standalone.of(REDIS.getHost(), REDIS.getMappedPort(6379));
            }
        };
    }

    // 모든 통합 테스트에서 실제 SMTP 대신 메모리에 메일을 쌓는다 (컨텍스트를 하나로 공유하려고 여기에 둠)
    @Bean
    @Primary
    RecordingEmailSender recordingEmailSender() {
        return new RecordingEmailSender();
    }
}
