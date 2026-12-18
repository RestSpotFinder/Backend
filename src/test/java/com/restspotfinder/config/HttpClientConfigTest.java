package com.restspotfinder.config;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpClientConfigTest {
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/fast", exchange -> {
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    @DisplayName("응답이 읽기 타임아웃보다 늦으면 기다리지 않고 실패한다")
    void readTimeout() {
        RestClient restClient = new HttpClientConfig()
                .externalApiRestClient(RestClient.builder(), Duration.ofSeconds(1), Duration.ofMillis(300));

        long startedAt = System.nanoTime();
        assertThatThrownBy(() -> restClient.get().uri(baseUrl + "/slow").retrieve().body(String.class))
                .isInstanceOf(ResourceAccessException.class);
        long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;

        assertThat(elapsedMillis).isLessThan(2_000);
    }

    @Test
    @DisplayName("타임아웃 안에 오는 응답은 정상적으로 받는다")
    void normalResponse() {
        RestClient restClient = new HttpClientConfig()
                .externalApiRestClient(RestClient.builder(), Duration.ofSeconds(1), Duration.ofSeconds(2));

        assertThat(restClient.get().uri(baseUrl + "/fast").retrieve().body(String.class)).isEqualTo("ok");
    }
}
