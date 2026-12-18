package com.restspotfinder.support;

import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 실제 PostGIS 컨테이너에 붙는 JPA 테스트의 공통 설정.
 * Docker 가 없으면 이 클래스를 상속한 테스트는 건너뛴다.
 * <p>
 * 여러 스레드에서 실제로 커밋되는 동작을 검증하므로 테스트 메서드를 트랜잭션으로 감싸지 않는다.
 * <p>
 * 컨테이너는 테스트 JVM 전체에서 하나만 띄운다. 테스트 클래스마다 띄우고 내리면, 설정이 같아
 * 스프링 컨텍스트를 캐시로 함께 쓰는 다음 클래스가 이미 내려간 컨테이너에 붙어 실패한다.
 * 컨테이너는 JVM 이 끝날 때 Testcontainers 가 정리한다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public abstract class PostgisTestSupport {
    @ServiceConnection
    static final PostgreSQLContainer POSTGIS = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"));

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            POSTGIS.start();
        }
    }
}
