package com.restspotfinder.alldata;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.PolylineCodec;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.domain.sleeparea.locator.SleepAreaLocator;
import com.restspotfinder.support.AreaFixtures;
import com.restspotfinder.support.AreaFixtures.RoadSegments;
import com.restspotfinder.support.AreaFixtures.Segment;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.restspotfinder.support.AreaFixtures.label;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 휴게소·졸음쉼터마다, 그 옆을 실제로 지나간 과거 검색 경로 구간(앞뒤 2km)으로 판정을 확인한다.
 * <p>
 * 구간은 기준 방향(진입 방위각, 없으면 가장 가까운 통과의 진행 방향)으로 지나간 것과 반대로 지나간 것을 하나씩 쓴다.
 * <ul>
 *     <li>양방향 휴게소: 두 방향 모두 보인다</li>
 *     <li>진입 방위각이 있는 곳: 진입 방향에서 보이고, 반대 방향에서는 안 보인다</li>
 *     <li>방위각 없는 단방향 휴게소: 두 방향 중 정확히 한 방향에서만 보인다 (오른쪽 규칙)</li>
 *     <li>방향이 확인되지 않은 졸음쉼터는 조회하지 않으므로 건너뛴다</li>
 * </ul>
 * 과거 경로가 지나가지 않은 곳은 네이버 Directions 5 로 받은 구간(scripts/fetch_live_segments.py)을 쓴다.
 * 네이버 구간에는 guide 로 만든 고속도로 구간이 있어 도로 종류 판정까지 실제 응답으로 확인한다.
 * 그래도 구간이 없는 곳은 건너뛰고(보고서에 목록), 데이터 문제로 알려진 곳은 fixtures/area-road-exceptions.json 에 이유와 함께 둔다.
 * 예외로 둔 곳이 나중에 통과하면 실패하므로, 데이터를 고치면 예외 목록에서도 빼야 한다.
 * <p>
 * 실행 후 build/reports/area-coverage.md 에 결과 요약이 남는다.
 */
class EveryAreaRealRoadTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Map<String, String> EXCEPTIONS = readExceptions();
    private static final Map<String, String> LIVE_FAILURES = AreaFixtures.liveSegmentFailures();

    private final RestAreaLocator restAreaLocator = new RestAreaLocator();
    private final SleepAreaLocator sleepAreaLocator = new SleepAreaLocator();

    @TestFactory
    @DisplayName("휴게소 774곳을 실제 도로 구간으로 확인한다")
    Stream<DynamicTest> everyRestArea() {
        return AreaFixtures.restAreas().stream()
                .map(restArea -> DynamicTest.dynamicTest(label(restArea), () -> verify(evaluate(restArea))));
    }

    @TestFactory
    @DisplayName("졸음쉼터 373곳을 실제 도로 구간으로 확인한다")
    Stream<DynamicTest> everySleepArea() {
        return AreaFixtures.sleepAreas().stream()
                .map(sleepArea -> DynamicTest.dynamicTest(label(sleepArea), () -> verify(evaluate(sleepArea))));
    }

    @TestFactory
    @DisplayName("네이버 실경로 구간을 고속도로 구간으로 바꾸면 일반도로 휴게소는 안 보인다")
    Stream<DynamicTest> generalRestAreasHiddenWhenRealSegmentIsExpressway() {
        Map<String, RoadSegments> segments = AreaFixtures.roadSegments();
        return AreaFixtures.restAreas().stream()
                .filter(restArea -> RestArea.ROAD_TYPE_GENERAL.equals(restArea.getRoadType()))
                .filter(restArea -> segments.containsKey("R" + restArea.getRestAreaId()))
                .flatMap(restArea -> Stream.of(segments.get("R" + restArea.getRestAreaId()).forward(),
                                segments.get("R" + restArea.getRestAreaId()).reverse())
                        .filter(segment -> segment != null && segment.live())
                        .map(segment -> DynamicTest.dynamicTest(label(restArea) + " 진행 " + Math.round(segment.heading()) + "°", () -> {
                            RoutePath path = pathOf(segment);
                            Assumptions.assumeTrue(found(segment, restArea), "이 방향에서는 원래 안 보임");
                            ExpresswayRanges.Spans allExpressway = ExpresswayRanges.decode("0-" + (path.size() - 1)).toSpans(path);
                            assertThat(restAreaLocator.locate(path, allExpressway, List.of(restArea)))
                                    .as("실제 응답에는 고속도로 구간이 '%s'", segment.expresswayRanges()).isEmpty();
                        })));
    }

    @Test
    @DisplayName("요약: 설명되지 않은 실패가 없고, 실제 경로로 확인한 곳이 충분하다")
    void summary() throws IOException {
        List<Result> results = new ArrayList<>();
        AreaFixtures.restAreas().forEach(restArea -> results.add(evaluate(restArea)));
        AreaFixtures.sleepAreas().forEach(sleepArea -> results.add(evaluate(sleepArea)));

        writeReport(results);

        assertThat(results).filteredOn(r -> r.status() == Status.PROBLEM && !EXCEPTIONS.containsKey(r.key()))
                .extracting(Result::describe).isEmpty();
        assertThat(EXCEPTIONS.keySet()).allSatisfy(key -> assertThat(results).anySatisfy(r -> assertThat(r.key()).isEqualTo(key)));
        long verified = results.stream().filter(r -> r.status() == Status.OK || r.status() == Status.PROBLEM).count();
        assertThat(verified).as("실제 경로로 확인한 곳 수").isGreaterThanOrEqualTo(950);
        long live = results.stream().filter(r -> r.status() != Status.SKIPPED && r.live()).count();
        assertThat(live).as("네이버 실경로(도로 종류 포함)로 확인한 곳 수").isGreaterThanOrEqualTo(45);
    }

    private void verify(Result result) {
        Assumptions.assumeTrue(result.status() != Status.SKIPPED, result::note);
        String exception = EXCEPTIONS.get(result.key());
        if (exception != null) {
            assertThat(result.problems())
                    .as("%s 는 예외 목록(%s)에 있지만 이제 통과한다. area-road-exceptions.json 에서 빼세요", result.label(), exception)
                    .isNotEmpty();
            return;
        }
        assertThat(result.problems()).as(result.label()).isEmpty();
    }

    private Result evaluate(RestArea restArea) {
        String key = "R" + restArea.getRestAreaId();
        RoadSegments segments = AreaFixtures.roadSegments().get(key);
        if (segments == null) {
            return Result.skipped(key, label(restArea), "반경 500m 안을 지나간 경로 없음: "
                    + LIVE_FAILURES.getOrDefault(key, "네이버 구간 미수집"));
        }
        Boolean forward = found(segments.forward(), restArea);
        Boolean reverse = found(segments.reverse(), restArea);

        List<String> problems = new ArrayList<>();
        if (RestArea.BOTH_DIRECTIONS.equals(restArea.getRouteDirection())) {
            expect(problems, "기준 방향", segments.forward(), forward, true);
            expect(problems, "반대 방향", segments.reverse(), reverse, true);
        } else if (restArea.getAccessBearing() != null) {
            expect(problems, "반대 방향", segments.reverse(), reverse, false);
            if (forward == null && problems.isEmpty()) {
                return Result.skipped(key, label(restArea), "진입 방위각(" + restArea.getAccessBearing() + "°) 방향으로 지나간 경로 없음"
                        + (reverse == null ? "" : " (반대 방향에서 안 보이는 것은 확인)"));
            }
            expect(problems, "진입 방향", segments.forward(), forward, true);
        } else {
            if (forward == null || reverse == null) {
                return Result.skipped(key, label(restArea), "방위각이 없고 한 방향으로만 지나간 경로가 있음");
            }
            if (forward == reverse) {
                problems.add("방위각 없는 단방향인데 " + (forward ? "두 방향 모두 보임" : "어느 방향에서도 안 보임")
                        + describe("기준", segments.forward()) + describe("반대", segments.reverse()));
            }
        }
        return Result.of(key, label(restArea), problems, isLive(segments));
    }

    private Result evaluate(SleepArea sleepArea) {
        String key = "S" + sleepArea.getSleepAreaId();
        if (!sleepArea.isDirectionConfirmed()) {
            return Result.skipped(key, label(sleepArea), "방향 미확인: 조회 대상 아님");
        }
        RoadSegments segments = AreaFixtures.roadSegments().get(key);
        if (segments == null) {
            return Result.skipped(key, label(sleepArea), "반경 300m 안을 지나간 경로 없음: "
                    + LIVE_FAILURES.getOrDefault(key, "네이버 구간 미수집"));
        }
        Boolean forward = found(segments.forward(), sleepArea);
        Boolean reverse = found(segments.reverse(), sleepArea);
        List<String> problems = new ArrayList<>();
        expect(problems, "반대 방향", segments.reverse(), reverse, false);
        if (forward == null && problems.isEmpty()) {
            return Result.skipped(key, label(sleepArea), "진입 방위각(" + sleepArea.getAccessBearing() + "°) 방향으로 지나간 경로 없음"
                    + (reverse == null ? "" : " (반대 방향에서 안 보이는 것은 확인)"));
        }
        expect(problems, "진입 방향", segments.forward(), forward, true);
        return Result.of(key, label(sleepArea), problems, isLive(segments));
    }

    private static void expect(List<String> problems, String direction, Segment segment, Boolean actual, boolean expected) {
        if (actual != null && actual != expected) {
            problems.add(direction + (expected ? "에서 안 보임" : "에서도 보임") + describe("", segment));
        }
    }

    private static boolean isLive(RoadSegments segments) {
        return (segments.forward() != null && segments.forward().live()) || (segments.reverse() != null && segments.reverse().live());
    }

    private static String describe(String prefix, Segment segment) {
        String source = segment.live() ? "네이버 실경로, 고속도로 구간 '" + segment.expresswayRanges() + "'" : "경로 " + segment.routeId();
        return String.format(" [%s%s, 진행 %.0f°, 거리 %.0fm]", prefix, source, segment.heading(), segment.distanceMeters());
    }

    /** 구간이 없으면 null */
    private Boolean found(Segment segment, RestArea restArea) {
        RoutePath path = pathOf(segment);
        return path == null ? null : !restAreaLocator.locate(path, segment.spans(path), List.of(restArea)).isEmpty();
    }

    private Boolean found(Segment segment, SleepArea sleepArea) {
        RoutePath path = pathOf(segment);
        return path == null ? null : !sleepAreaLocator.locate(path, segment.spans(path), List.of(sleepArea)).isEmpty();
    }

    private static RoutePath pathOf(Segment segment) {
        if (segment == null) {
            return null;
        }
        Coordinate[] coordinates = PolylineCodec.decode(segment.polyline());
        if (coordinates.length < 2) {
            return null;
        }
        return RoutePath.from(new GeometryFactory().createLineString(coordinates));
    }

    private static void writeReport(List<Result> results) throws IOException {
        Map<Status, List<Result>> byStatus = new EnumMap<>(Status.class);
        results.forEach(r -> byStatus.computeIfAbsent(r.status(), s -> new ArrayList<>()).add(r));

        StringBuilder report = new StringBuilder("# 휴게소·졸음쉼터 실제 도로 검증 결과\n\n");
        report.append("| 결과 | 수 |\n|---|---|\n");
        for (Status status : Status.values()) {
            report.append("| ").append(status.label).append(" | ").append(byStatus.getOrDefault(status, List.of()).size()).append(" |\n");
        }
        report.append("\n통과·문제 중 네이버 실경로(도로 종류 포함)로 확인한 곳: ")
                .append(results.stream().filter(r -> r.status() != Status.SKIPPED && r.live()).count()).append("\n");
        report.append("\n## 문제 (예외 목록 포함)\n\n");
        for (Result r : byStatus.getOrDefault(Status.PROBLEM, List.of())) {
            report.append("- ").append(r.describe());
            if (EXCEPTIONS.containsKey(r.key())) {
                report.append(" — 예외: ").append(EXCEPTIONS.get(r.key()));
            }
            report.append('\n');
        }
        report.append("\n## 건너뜀\n\n");
        Map<String, List<Result>> byNote = new LinkedHashMap<>();
        byStatus.getOrDefault(Status.SKIPPED, List.of()).forEach(r -> byNote.computeIfAbsent(r.note().replaceAll("\\(\\d+°\\)", ""), n -> new ArrayList<>()).add(r));
        byNote.forEach((note, list) -> {
            report.append("### ").append(note).append(" (").append(list.size()).append(")\n\n");
            list.forEach(r -> report.append("- ").append(r.label()).append('\n'));
            report.append('\n');
        });
        Path out = Path.of("build", "reports", "area-coverage.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, report.toString());
    }

    private static Map<String, String> readExceptions() {
        try (InputStream in = EveryAreaRealRoadTest.class.getResourceAsStream("/fixtures/area-road-exceptions.json")) {
            Map<String, String> map = new LinkedHashMap<>();
            if (in == null) {
                return map;
            }
            JsonNode root = OBJECT_MAPPER.readTree(in);
            for (Map.Entry<String, JsonNode> entry : root.properties()) {
                map.put(entry.getKey(), entry.getValue().asString());
            }
            return map;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private enum Status {
        OK("통과"), PROBLEM("문제"), SKIPPED("건너뜀");

        private final String label;

        Status(String label) {
            this.label = label;
        }
    }

    private record Result(String key, String label, Status status, List<String> problems, String note, boolean live) {
        static Result of(String key, String label, List<String> problems, boolean live) {
            return new Result(key, label, problems.isEmpty() ? Status.OK : Status.PROBLEM, problems, "", live);
        }

        static Result skipped(String key, String label, String note) {
            return new Result(key, label, Status.SKIPPED, List.of(), note, false);
        }

        String describe() {
            return label + ": " + String.join("; ", problems);
        }
    }
}
