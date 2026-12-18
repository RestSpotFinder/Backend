package com.restspotfinder.route.compare;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.restarea.locator.RestAreaLocator;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.entity.KakaoRoute;
import com.restspotfinder.domain.route.entity.NaverRoute;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.route.service.KakaoRouteService;
import com.restspotfinder.domain.route.service.NaverRouteService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 같은 출발·도착지를 네이버 Directions 5 와 카카오모빌리티 길찾기에 동시에 보내 결과를 비교한다.
 * <p>
 * 실제 API 를 부르므로 평소 테스트에서는 빠진다. 키를 환경변수로 넣고 아래처럼 직접 실행한다.
 * <pre>
 * $env:NCP_CLIENT_ID = '...'; $env:NCP_CLIENT_SECRET = '...'; $env:KAKAO_REST_API_KEY = '...'
 * .\gradlew.bat test -ProuteComparison --tests "*NaverKakaoRouteComparisonTest"
 * </pre>
 * 결과는 build/reports/route-comparison/ 에 마크다운으로 남는다.
 * 카카오 약관상 길찾기 결과는 저장할 수 없으므로 이 보고서는 비교 판단에만 쓰고 저장소에 커밋하지 않는다.
 * 실시간 교통이 반영되므로 시간은 실행 시각마다 달라진다.
 */
@Tag("route-comparison")
@EnabledIfEnvironmentVariable(named = "NCP_CLIENT_ID", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NCP_CLIENT_SECRET", matches = ".+")
@EnabledIfEnvironmentVariable(named = "KAKAO_REST_API_KEY", matches = ".+")
class NaverKakaoRouteComparisonTest {
    private static final String NAVER_DIRECTIONS_URL = "https://maps.apigw.ntruss.com/map-direction/v1/driving";
    private static final String KAKAO_DIRECTIONS_URL = "https://apis-navi.kakaomobility.com/v1/directions";

    /** 이름, 출발 "경도,위도", 도착 "경도,위도" */
    private static final List<Pair> PAIRS = List.of(
            new Pair("모란역 → 부산역", "127.1293,37.4321", "129.0414,35.1151"),
            new Pair("부산역 → 모란역", "129.0414,35.1151", "127.1293,37.4321"),
            new Pair("서울역 → 부산역", "126.9707,37.5547", "129.0414,35.1151"),
            new Pair("강남역 → 강릉역", "127.0276,37.4979", "128.9469,37.7637"),
            new Pair("판교역 → 대전역", "127.1112,37.3948", "127.4344,36.3323"),
            new Pair("서울역 → 광주송정역", "126.9707,37.5547", "126.7930,35.1373"),
            new Pair("인천공항 → 속초시청", "126.4505,37.4491", "128.5918,38.2070"),
            new Pair("수원역 → 전주역", "127.0001,37.2659", "127.1622,35.8497"),
            new Pair("동대구역 → 광주송정역", "128.6286,35.8794", "126.7930,35.1373"),
            new Pair("서울역 → 목포역", "126.9707,37.5547", "126.3880,34.7911"),
            new Pair("대전역 → 울산역", "127.4344,36.3323", "129.1386,35.5513"),
            new Pair("서울역 → 여수엑스포역", "126.9707,37.5547", "127.7476,34.7525"),
            new Pair("청주시청 → 원주시청", "127.4890,36.6424", "127.9200,37.3422"),
            new Pair("서울역 → 포항역", "126.9707,37.5547", "129.3436,36.0718"),
            new Pair("대전역 → 진주시청", "127.4344,36.3323", "128.1077,35.1802"),
            new Pair("천안아산역 → 강릉역", "127.1047,36.7945", "128.9469,37.7637"),
            new Pair("의정부역 → 춘천역", "127.0475,37.7386", "127.7166,37.8847"),
            new Pair("부산역 → 광주송정역", "129.0414,35.1151", "126.7930,35.1373"),
            new Pair("킨텍스 → 평택역", "126.7450,37.6688", "127.0858,36.9908"),
            new Pair("부산역 → 동대구역", "129.0414,35.1151", "128.6286,35.8794"),
            new Pair("원주시청 → 동대구역", "127.9200,37.3422", "128.6286,35.8794"));

    /** 네이버 옵션과 같은 성격의 카카오 우선순위 */
    private static final List<OptionPair> OPTIONS = List.of(
            new OptionPair(RouteOption.optimal, "RECOMMEND", "추천"),
            new OptionPair(RouteOption.fast, "TIME", "빠른 길"));

    private final RestAreaLocator locator = new RestAreaLocator();

    @Test
    @DisplayName("네이버와 카카오 길찾기 결과를 구간별로 비교해 보고서로 남긴다")
    void compare() throws IOException {
        RestClient restClient = RestClient.create();
        NaverRouteService naver = new NaverRouteService(restClient,
                env("NCP_DIRECTIONS_URL", NAVER_DIRECTIONS_URL), System.getenv("NCP_CLIENT_ID"), System.getenv("NCP_CLIENT_SECRET"));
        KakaoRouteService kakao = new KakaoRouteService(restClient,
                env("KAKAO_DIRECTIONS_URL", KAKAO_DIRECTIONS_URL), System.getenv("KAKAO_REST_API_KEY"));
        List<RestArea> restAreas = loadRestAreas();

        List<Row> rows = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        for (Pair pair : PAIRS) {
            List<NaverRoute> naverRoutes;
            try {
                naverRoutes = naver.getRouteData(request(pair));
            } catch (RuntimeException e) {
                failures.add(pair.name() + " 네이버 실패: " + e.getMessage());
                continue;
            }
            for (OptionPair option : OPTIONS) {
                NaverRoute naverRoute = naverRoutes.stream()
                        .filter(route -> route.getOption() == option.naver())
                        .findFirst()
                        .orElse(null);
                if (naverRoute == null) {
                    failures.add(pair.name() + " 네이버 " + option.label() + " 경로 없음");
                    continue;
                }
                try {
                    KakaoRoute kakaoRoute = kakao.getRoutes(pair.start(), pair.goal(), null, option.kakao(), false).get(0);
                    rows.add(row(pair, option, naverRoute, kakaoRoute, restAreas));
                } catch (RuntimeException e) {
                    failures.add(pair.name() + " 카카오 " + option.label() + " 실패: " + e.getMessage());
                }
            }
        }

        String report = report(rows, failures);
        Path output = Path.of("build", "reports", "route-comparison",
                "route-comparison-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".md");
        Files.createDirectories(output.getParent());
        Files.writeString(output, report, StandardCharsets.UTF_8);
        System.out.println(report);
        System.out.println("보고서: " + output.toAbsolutePath());

        assertThat(rows).as("비교에 성공한 구간이 하나도 없음. 실패: %s", failures).isNotEmpty();
    }

    private Row row(Pair pair, OptionPair option, NaverRoute naverRoute, KakaoRoute kakaoRoute, List<RestArea> restAreas) {
        RoutePath naverPath = pathOf(naverRoute.getPath());
        RoutePath kakaoPath = pathOf(kakaoRoute.path());
        List<String> naverRestAreas = restAreaNames(naverPath, restAreas);
        List<String> kakaoRestAreas = restAreaNames(kakaoPath, restAreas);
        return new Row(pair.name(), option.label(),
                Integer.parseInt(naverRoute.getDistance()), kakaoRoute.distanceMeters(),
                Long.parseLong(naverRoute.getDuration()) / 1000, kakaoRoute.durationSeconds(),
                Integer.parseInt(naverRoute.getTollFare()), kakaoRoute.tollFare(),
                RouteComparison.overlapRatio(naverPath, kakaoPath),
                RouteComparison.overlapRatio(kakaoPath, naverPath),
                naverRestAreas.size(), kakaoRestAreas.size(),
                RouteComparison.restAreaDiff(naverRestAreas, kakaoRestAreas),
                kakaoRoute.roadNames().stream().filter(name -> name.contains("고속도로")).distinct().toList());
    }

    private List<String> restAreaNames(RoutePath path, List<RestArea> restAreas) {
        return locator.locate(path, restAreas).stream().map(located -> located.restArea().getName()).toList();
    }

    private static String report(List<Row> rows, List<String> failures) {
        StringBuilder out = new StringBuilder();
        out.append("# 네이버·카카오 길찾기 비교\n\n");
        out.append("- 실행 시각: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))).append('\n');
        out.append("- 네이버 추천(traoptimal) ↔ 카카오 RECOMMEND, 네이버 빠른 길(trafast) ↔ 카카오 TIME\n");
        out.append("- 경로 겹침: 상대 경로에서 ").append((int) RouteComparison.SAMPLE_STEP_M)
                .append("m 마다 뽑은 점 중 ").append((int) RouteComparison.SAME_ROAD_TOLERANCE_M)
                .append("m 안에 기준 경로가 있는 비율\n\n");

        out.append("## 요약\n\n");
        for (OptionPair option : OPTIONS) {
            List<Row> optionRows = rows.stream().filter(row -> row.option().equals(option.label())).toList();
            if (optionRows.isEmpty()) {
                continue;
            }
            out.append("### ").append(option.label()).append(" (").append(optionRows.size()).append("구간)\n\n");
            out.append("| 항목 | 값 |\n|---|---|\n");
            out.append("| 거리 차이 평균 | ").append(percent(optionRows.stream().mapToDouble(Row::distanceGap).average().orElse(0))).append(" |\n");
            out.append("| 시간 차이 평균 | ").append(percent(optionRows.stream().mapToDouble(Row::durationGap).average().orElse(0))).append(" |\n");
            out.append("| 카카오가 더 빠르다고 본 구간 | ").append(optionRows.stream().filter(row -> row.kakaoSeconds() < row.naverSeconds()).count()).append(" |\n");
            out.append("| 통행료 같은 구간 | ").append(optionRows.stream().filter(row -> row.naverToll() == row.kakaoToll()).count()).append(" |\n");
            out.append("| 경로 겹침 평균 | ").append(percent(optionRows.stream().mapToDouble(Row::overlap).average().orElse(0))).append(" |\n");
            out.append("| 휴게소 목록 같은 구간 | ").append(optionRows.stream().filter(row -> row.restAreas().same()).count()).append(" |\n\n");
        }

        out.append("## 구간별\n\n");
        out.append("| 구간 | 옵션 | 거리 km (N / K) | 시간 분 (N / K) | 통행료 원 (N / K) | 경로 겹침 | 휴게소 수 (N / K / 공통) |\n");
        out.append("|---|---|---|---|---|---|---|\n");
        for (Row row : rows) {
            out.append("| ").append(row.name())
                    .append(" | ").append(row.option())
                    .append(" | ").append(km(row.naverMeters())).append(" / ").append(km(row.kakaoMeters()))
                    .append(" | ").append(row.naverSeconds() / 60).append(" / ").append(row.kakaoSeconds() / 60)
                    .append(" | ").append(String.format(Locale.KOREA, "%,d / %,d", row.naverToll(), row.kakaoToll()))
                    .append(" | ").append(percent(row.overlap()))
                    .append(" | ").append(row.naverRestAreaCount()).append(" / ").append(row.kakaoRestAreaCount())
                    .append(" / ").append(row.restAreas().common().size())
                    .append(" |\n");
        }

        out.append("\n## 휴게소가 다른 구간\n\n");
        List<Row> differing = rows.stream().filter(row -> !row.restAreas().same()).toList();
        if (differing.isEmpty()) {
            out.append("없음\n");
        }
        for (Row row : differing) {
            out.append("- **").append(row.name()).append(" (").append(row.option()).append(")**")
                    .append(" 네이버에만: ").append(orNone(row.restAreas().onlyNaver()))
                    .append(" / 카카오에만: ").append(orNone(row.restAreas().onlyKakao()))
                    .append(" / 카카오 고속도로: ").append(orNone(row.kakaoHighways())).append('\n');
        }

        if (!failures.isEmpty()) {
            out.append("\n## 실패\n\n");
            failures.forEach(failure -> out.append("- ").append(failure).append('\n'));
        }
        return out.toString();
    }

    private static RouteRequestDTO request(Pair pair) {
        RouteRequestDTO request = new RouteRequestDTO();
        request.setStart(pair.start());
        request.setGoal(pair.goal());
        request.setPage(1);
        return request;
    }

    private static RoutePath pathOf(Coordinate[] coordinates) {
        return RoutePath.from(new GeometryFactory().createLineString(coordinates));
    }

    private static List<RestArea> loadRestAreas() throws IOException {
        List<RestArea> restAreas = new ArrayList<>();
        try (InputStream inputStream = NaverKakaoRouteComparisonTest.class.getResourceAsStream("/fixtures/rest-areas.json")) {
            for (JsonNode node : new ObjectMapper().readTree(Objects.requireNonNull(inputStream))) {
                restAreas.add(RestArea.builder()
                        .restAreaId(node.get("restAreaId").asLong())
                        .name(node.get("name").asString())
                        .routeName(node.get("routeName").asString())
                        .routeDirection(node.get("routeDirection").asString())
                        .latitude(node.get("latitude").asDouble())
                        .longitude(node.get("longitude").asDouble())
                        .accessBearing(node.get("accessBearing").isNull() ? null : node.get("accessBearing").asInt())
                        .build());
            }
        }
        return restAreas;
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String km(int meters) {
        return String.format(Locale.KOREA, "%.1f", meters / 1000.0);
    }

    private static String percent(double ratio) {
        return String.format(Locale.KOREA, "%.0f%%", ratio * 100);
    }

    private static String orNone(List<String> values) {
        return values.isEmpty() ? "없음" : String.join(", ", values);
    }

    private record Pair(String name, String start, String goal) {
    }

    private record OptionPair(RouteOption naver, String kakao, String label) {
    }

    private record Row(String name, String option, int naverMeters, int kakaoMeters, long naverSeconds, long kakaoSeconds,
                       int naverToll, int kakaoToll, double naverCoveredByKakao, double kakaoCoveredByNaver,
                       int naverRestAreaCount, int kakaoRestAreaCount, RouteComparison.RestAreaDiff restAreas,
                       List<String> kakaoHighways) {
        /** 두 경로가 서로 겹치는 정도. 한쪽만 돌아가도 낮게 나오도록 두 방향 중 작은 값 */
        double overlap() {
            return Math.min(naverCoveredByKakao, kakaoCoveredByNaver);
        }

        double distanceGap() {
            return Math.abs(kakaoMeters - naverMeters) / (double) naverMeters;
        }

        double durationGap() {
            return Math.abs(kakaoSeconds - naverSeconds) / (double) naverSeconds;
        }
    }
}
