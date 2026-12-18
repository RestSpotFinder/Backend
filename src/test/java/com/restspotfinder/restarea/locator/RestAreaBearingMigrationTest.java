package com.restspotfinder.restarea.locator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 운영 DB 에 실행할 진입 방위각 마이그레이션과 테스트 fixture(rest-areas.json)가 같은 값을 갖는지 확인한다.
 * fixture 는 마이그레이션을 모두 실행한 뒤의 운영 데이터를 본뜬 것이다.
 */
class RestAreaBearingMigrationTest {
    private static final Path MIGRATION_DIR = Path.of("db/migration");
    private static final Pattern UPDATE = Pattern.compile(
            "UPDATE rest_area SET access_bearing\\s*=\\s*(\\d+)\\s+WHERE rest_area_id\\s*=\\s*(\\d+)");
    /** 지나간 경로 기록이 없어 방위각을 정할 수 없는 휴게소 (양주·의정부(구리)는 좌표도 실제 위치와 다르다) */
    private static final Set<Long> NO_PASSES = Set.of(128L, 161L, 162L);

    @Test
    @DisplayName("마이그레이션의 진입 방위각과 fixture 의 값이 같다")
    void fixtureMatchesMigrations() throws IOException {
        Map<Long, Integer> migrated = migratedBearings();
        Map<Long, JsonNode> fixture = fixtureById();

        assertThat(migrated).isNotEmpty();
        migrated.forEach((id, bearing) -> {
            assertThat(fixture).containsKey(id);
            assertThat(fixture.get(id).get("accessBearing").asInt()).as("rest_area_id = %d", id).isEqualTo(bearing);
        });
        fixture.forEach((id, node) -> {
            if (!node.get("accessBearing").isNull()) {
                assertThat(migrated).as("fixture 에만 있는 방위각 rest_area_id = %d", id).containsKey(id);
            }
        });
    }

    @Test
    @DisplayName("단방향 휴게소 중 진입 방위각이 없는 곳은 지나간 경로 기록이 없는 3곳뿐이다")
    void onlyUnvisitedLackBearing() throws IOException {
        Set<Long> missing = new TreeSet<>();
        fixtureById().forEach((id, node) -> {
            if (!"양방향".equals(node.get("routeDirection").asString()) && node.get("accessBearing").isNull()) {
                missing.add(id);
            }
        });

        assertThat(missing).isEqualTo(new TreeSet<>(NO_PASSES));
    }

    private static Map<Long, Integer> migratedBearings() throws IOException {
        Map<Long, Integer> bearings = new HashMap<>();
        try (Stream<Path> files = Files.list(MIGRATION_DIR)) {
            for (Path file : files.filter(f -> f.getFileName().toString().contains("access_bearing")).sorted().toList()) {
                Matcher matcher = UPDATE.matcher(Files.readString(file, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    bearings.put(Long.parseLong(matcher.group(2)), Integer.parseInt(matcher.group(1)));
                }
            }
        }
        return bearings;
    }

    private static Map<Long, JsonNode> fixtureById() throws IOException {
        Map<Long, JsonNode> byId = new HashMap<>();
        try (InputStream inputStream = RestAreaBearingMigrationTest.class.getResourceAsStream("/fixtures/rest-areas.json")) {
            for (JsonNode node : new ObjectMapper().readTree(inputStream)) {
                byId.put(node.get("restAreaId").asLong(), node);
            }
        }
        return byId;
    }
}
