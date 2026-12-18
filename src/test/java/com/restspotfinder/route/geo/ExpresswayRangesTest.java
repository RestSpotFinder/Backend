package com.restspotfinder.route.geo;

import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.ExpresswayRanges.Guide;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.support.Geo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.restspotfinder.support.Geo.en;
import static org.assertj.core.api.Assertions.assertThat;

class ExpresswayRangesTest {
    private static final int TURN_RIGHT = 3;
    private static final int KEEP_LEFT_AT_JUNCTION = 41;
    private static final int EXPRESSWAY_ENTRY = 50;
    private static final int EXPRESSWAY_EXIT = 51;
    private static final int URBAN_EXPRESSWAY_ENTRY = 68;
    private static final int URBAN_EXPRESSWAY_EXIT = 69;
    private static final int TOLLGATE = 121;

    /** 정북으로 20km. 좌표가 100m 간격이라 인덱스 i 는 출발지에서 i * 100m 지점이다 */
    private final RoutePath northbound = Geo.path(en(0, 0), en(0, 20_000));

    @Test
    @DisplayName("고속도로 진입부터 출구까지가 한 구간이고, 분기점·톨게이트에서는 끊기지 않는다")
    void entryToExit() {
        ExpresswayRanges ranges = ExpresswayRanges.fromGuides(List.of(
                new Guide(5, TURN_RIGHT),
                new Guide(20, EXPRESSWAY_ENTRY),
                new Guide(40, TOLLGATE),
                new Guide(90, KEEP_LEFT_AT_JUNCTION),
                new Guide(150, EXPRESSWAY_EXIT),
                new Guide(160, TURN_RIGHT)), 200);

        assertThat(ranges.encode()).isEqualTo("20-150");
    }

    @Test
    @DisplayName("고속도로에서 도시고속도로로 넘어가면 고속도로 구간이 끝난다")
    void urbanExpresswayEndsRange() {
        ExpresswayRanges ranges = ExpresswayRanges.fromGuides(List.of(
                new Guide(10, URBAN_EXPRESSWAY_ENTRY),
                new Guide(30, EXPRESSWAY_ENTRY),
                new Guide(120, URBAN_EXPRESSWAY_ENTRY),
                new Guide(140, URBAN_EXPRESSWAY_EXIT)), 200);

        assertThat(ranges.encode()).isEqualTo("30-120");
    }

    @Test
    @DisplayName("출구 없이 경로가 끝나면 경로 끝까지 고속도로로 본다")
    void openEndedRange() {
        ExpresswayRanges ranges = ExpresswayRanges.fromGuides(List.of(
                new Guide(20, EXPRESSWAY_ENTRY),
                new Guide(60, EXPRESSWAY_EXIT),
                new Guide(100, EXPRESSWAY_ENTRY),
                new Guide(130, EXPRESSWAY_ENTRY)), 200);

        assertThat(ranges.encode()).isEqualTo("20-60,100-200");
    }

    /** 실제 네이버 응답(2026-12-18)의 안내 코드 순서 {pointIndex, type}. 좌표는 쓰지 않는다 */
    @Test
    @DisplayName("실제 응답: 서울시청 → 부산시청은 한남IC 진입부터 동래IC(도시고속도로) 출구까지 한 구간이다")
    void realSeoulToBusan() {
        int[][] guides = {{5, 3}, {11, 3}, {35, 3}, {58, 2}, {69, 3}, {134, 121}, {154, 55}, {174, 4}, {206, 42},
                {208, 50}, {399, 121}, {444, 41}, {1067, 41}, {1236, 41}, {1464, 41}, {1695, 41}, {3093, 41}, {3188, 41},
                {3227, 5}, {4005, 123}, {4057, 41}, {4089, 121}, {4132, 5}, {4140, 1}, {4251, 4}, {4253, 121}, {4302, 69},
                {4325, 121}, {4381, 3}, {4413, 88}};

        assertThat(ExpresswayRanges.fromGuides(guides(guides), 4413).encode()).isEqualTo("208-4302");
    }

    @Test
    @DisplayName("실제 응답: 서울 → 양평은 올림픽대로(도시고속도로)를 지나 강일IC~미사 구간만 고속도로다")
    void realSeoulToYangpyeong() {
        int[][] guides = {{1, 2}, {141, 2}, {156, 68}, {333, 50}, {357, 67}, {398, 64}, {409, 56}, {438, 56},
                {457, 4}, {468, 5}, {483, 5}, {504, 5}, {520, 5}, {1019, 5}, {1072, 3}, {1105, 2}, {1120, 88}};

        assertThat(ExpresswayRanges.fromGuides(guides(guides), 1120).encode()).isEqualTo("333-357");
    }

    @Test
    @DisplayName("실제 응답: 춘천 → 속초(44번 국도)는 고속도로가 없다. 미시령 톨게이트도 고속도로로 보지 않는다")
    void realChuncheonToSokcho() {
        int[][] guides = {{1, 2}, {6, 2}, {15, 2}, {44, 13}, {47, 1}, {98, 14}, {111, 13}, {174, 1}, {188, 8},
                {281, 5}, {301, 100}, {330, 4}, {406, 99}, {775, 91}, {913, 97}, {932, 5}, {1446, 4}, {1580, 2},
                {2034, 121}, {2275, 14}, {2291, 2}, {2296, 3}, {2303, 3}, {2307, 88}};

        ExpresswayRanges ranges = ExpresswayRanges.fromGuides(guides(guides), 2307);
        assertThat(ranges.isKnown()).isTrue();
        assertThat(ranges.encode()).isEmpty();
    }

    private static List<Guide> guides(int[][] pairs) {
        return java.util.Arrays.stream(pairs).map(pair -> new Guide(pair[0], pair[1])).toList();
    }

    @Test
    @DisplayName("저장 문자열에서 복원한다: null 은 정보 없음, 빈 문자열은 고속도로 없음")
    void decode() {
        assertThat(ExpresswayRanges.decode(null).isKnown()).isFalse();
        assertThat(ExpresswayRanges.decode(null).encode()).isNull();
        assertThat(ExpresswayRanges.decode("").isKnown()).isTrue();
        assertThat(ExpresswayRanges.decode("").encode()).isEmpty();
        assertThat(ExpresswayRanges.decode("20-60,100-200").encode()).isEqualTo("20-60,100-200");
        assertThat(ExpresswayRanges.fromGuides(List.of(new Guide(3, TURN_RIGHT)), 200).encode()).isEmpty();
    }

    @Test
    @DisplayName("구간 경계에서 300m 안쪽은 고속도로·일반도로 어느 쪽으로도 단정하지 않는다")
    void boundaryMargin() {
        // 5km ~ 15km 가 고속도로
        ExpresswayRanges.Spans spans = ExpresswayRanges.decode("50-150").toSpans(northbound);

        assertThat(spans.clearlyOnExpressway(10_000)).isTrue();
        assertThat(spans.clearlyOffExpressway(10_000)).isFalse();

        assertThat(spans.clearlyOnExpressway(5_100)).isFalse();
        assertThat(spans.clearlyOffExpressway(4_800)).isFalse();

        assertThat(spans.clearlyOffExpressway(2_000)).isTrue();
        assertThat(spans.clearlyOnExpressway(2_000)).isFalse();
        assertThat(spans.clearlyOffExpressway(17_000)).isTrue();
    }

    @Test
    @DisplayName("정보 없는 경로와 경로보다 긴 인덱스")
    void unknownAndOutOfRange() {
        assertThat(ExpresswayRanges.Spans.UNKNOWN.clearlyOnExpressway(10_000)).isFalse();
        assertThat(ExpresswayRanges.Spans.UNKNOWN.clearlyOffExpressway(10_000)).isFalse();

        ExpresswayRanges.Spans spans = ExpresswayRanges.decode("150-999").toSpans(northbound);
        assertThat(spans.clearlyOnExpressway(19_000)).isTrue();
    }
}
