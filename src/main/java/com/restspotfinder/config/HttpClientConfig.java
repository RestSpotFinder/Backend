package com.restspotfinder.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 외부 API(네이버, 한국도로공사) 호출에 쓰는 공용 HTTP 클라이언트.
 * 호출마다 클라이언트를 새로 만들지 않고, 응답이 늦어져도 요청 스레드가 무한정 붙잡히지 않도록 타임아웃을 둔다.
 */
@Configuration
public class HttpClientConfig {
    @Bean
    public RestClient externalApiRestClient(
            RestClient.Builder builder,
            @Value("${external-api.connect-timeout:3s}") Duration connectTimeout,
            @Value("${external-api.read-timeout:10s}") Duration readTimeout) {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(connectTimeout)
                .withReadTimeout(readTimeout);

        return builder
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings))
                .build();
    }
}
