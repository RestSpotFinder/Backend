package com.restspotfinder.config;

import org.springframework.boot.web.server.Compression;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/**
 * JSON 응답 gzip 압축.
 * 경로 응답은 좌표 수천 개가 담겨 수백 KB 에 이르므로 압축 효과가 크다.
 */
@Configuration
public class CompressionConfig {
    @Bean
    public WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> responseCompression() {
        return factory -> {
            Compression compression = new Compression();
            compression.setEnabled(true);
            compression.setMimeTypes(new String[]{"application/json"});
            compression.setMinResponseSize(DataSize.ofKilobytes(2));
            factory.setCompression(compression);
        };
    }
}
