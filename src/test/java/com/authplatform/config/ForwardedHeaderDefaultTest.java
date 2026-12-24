package com.authplatform.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Loads the shipped application.properties (src/test/resources would otherwise shadow it) and needs a real
// server, because forwarded headers are applied by the servlet container, which MockMvc skips.
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        args = "--spring.config.location=file:src/main/resources/application.properties",
        properties = {
                "JWT_SECRET=test-secret-key-for-unit-tests-only-32ch",
                "spring.datasource.url=jdbc:h2:mem:forwardedheaderdb",
                "app.ratelimit.login.capacity=3",
                "spring.main.cloud-platform=kubernetes"
        })
class ForwardedHeaderDefaultTest {

    @LocalServerPort
    int port;

    @Test
    void forgedForwardedForDoesNotBuyANewBucketOnACloudPlatform() throws IOException, InterruptedException {
        HttpClient client = HttpClient.newHttpClient();
        List<Integer> statuses = new ArrayList<>();

        for (int i = 1; i <= 4; i++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auth/login"))
                    .header("Content-Type", "application/json")
                    .header("X-Forwarded-For", "203.0.113." + i)
                    .POST(HttpRequest.BodyPublishers.ofString(
                            "{\"email\":\"nobody@example.com\",\"password\":\"wrongpass1\"}"))
                    .build();
            statuses.add(client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }

        assertThat(statuses).containsExactly(401, 401, 401, 429);
    }
}
