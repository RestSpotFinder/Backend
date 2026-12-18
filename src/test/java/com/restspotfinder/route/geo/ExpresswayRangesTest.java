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
