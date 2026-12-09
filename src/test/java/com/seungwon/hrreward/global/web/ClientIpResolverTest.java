package com.seungwon.hrreward.global.web;

import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.global.auth.SecureTokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

// 실제 Tomcat으로 띄워서, 프록시 설정에 따라 IP별 요청 제한 키가 어떤 IP로 잡히는지 확인한다
class ClientIpResolverTest {

    private static final String IP_KEY_PREFIX = "rl:password_reset_request_ip:";

    abstract static class Base {

        @LocalServerPort
        int port;

        @Autowired
        StringRedisTemplate redisTemplate;

        @AfterEach
        void tearDown() {
            redisTemplate.execute(connection -> {
                connection.serverCommands().flushAll();
                return null;
            }, true);
        }

        void requestWithForwardedFor(String forwardedFor) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/password-reset/request"))
                    .header("Content-Type", "application/json")
                    .header("X-Forwarded-For", forwardedFor)
                    .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"none@test.com\"}"))
                    .build();
            try (HttpClient client = HttpClient.newHttpClient()) {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(202);
            }
        }

        boolean countedAs(String ip) {
            return Boolean.TRUE.equals(redisTemplate.hasKey(IP_KEY_PREFIX + SecureTokens.sha256(ip)));
        }
    }

    // 배포 설정: 바로 앞 프록시(127.0.0.1)를 신뢰하면 그 프록시가 붙인 X-Forwarded-For의 주소를 쓴다
    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
            "server.forward-headers-strategy=native",
            "server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|0:0:0:0:0:0:0:1"
    })
    @Import(TestcontainersConfiguration.class)
    class BehindTrustedProxy extends Base {

        @Test
        void usesForwardedClientIp() throws Exception {
            requestWithForwardedFor("203.0.113.7");

            assertThat(countedAs("203.0.113.7")).isTrue();
            assertThat(countedAs("127.0.0.1")).isFalse();
        }

        // 클라이언트가 가짜 주소를 미리 넣어도 프록시가 오른쪽에 붙인 실제 주소를 쓴다
        @Test
        void ignoresSpoofedAddressPrependedByClient() throws Exception {
            requestWithForwardedFor("198.51.100.1, 203.0.113.7");

            assertThat(countedAs("203.0.113.7")).isTrue();
            assertThat(countedAs("198.51.100.1")).isFalse();
        }
    }

    // 기본 설정(프록시 신뢰 안 함): 아무나 보낼 수 있는 X-Forwarded-For는 무시하고 접속 주소를 쓴다
    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @Import(TestcontainersConfiguration.class)
    class WithoutProxyConfiguration extends Base {

        @Test
        void ignoresForwardedHeader() throws Exception {
            requestWithForwardedFor("203.0.113.7");

            assertThat(countedAs("203.0.113.7")).isFalse();
            assertThat(countedAs("127.0.0.1")).isTrue();
        }
    }
}
