package com.restspotfinder;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@Tag("integration") // 실제 DB·외부 API 설정이 필요하다: ./gradlew test -PincludeIntegration
@SpringBootTest
class RestSpotFinderApplicationTests {

    @Test
    void contextLoads() {
    }

}
