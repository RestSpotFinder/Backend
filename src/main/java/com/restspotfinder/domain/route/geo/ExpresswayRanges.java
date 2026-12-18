package com.restspotfinder.domain.route.geo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 경로 중 고속도로를 달리는 구간.
 * <p>
 * 네이버 Directions 5 응답의 guide(안내) 코드로 만든다. 고속도로 진입 코드부터 다음 진출 코드까지가 한 구간이다.
 * 분기점(JC)은 진출 코드 없이 오므로 고속도로끼리 갈아타도 구간이 끊기지 않는다.
 * <p>
 * 구간은 경로 좌표(path) 인덱스로 저장하고, 판정할 때 {@link RoutePath} 로 출발지 기준 거리(m)로 바꾼다.
 * 도로 종류 정보가 없는 경로(이 기능 이전에 저장된 경로)는 {@link #unknown()} 이고, 아무것도 거르지 않는다.
 */
public final class ExpresswayRanges {
    /** IC 부근에서 판정이 흔들리지 않도록 구간 경계에 두는 여유 */
    public static final double BOUNDARY_MARGIN_METERS = 300;

    private static final Set<Integer> EXPRESSWAY_ENTRY = Set.of(50, 57, 66);
    /** 고속도로를 벗어나는 코드: 고속도로·도시고속도로·자동차전용도로 출구, 도시고속도로·자동차전용도로 진입 */
    private static final Set<Integer> EXPRESSWAY_END = Set.of(51, 58, 67, 52, 53, 59, 60, 68, 69, 75, 76, 77, 78, 79, 80);

    private static final ExpresswayRanges UNKNOWN = new ExpresswayRanges(null);

    /** null 이면 정보 없음 */
    private final List<IndexRange> ranges;

    private ExpresswayRanges(List<IndexRange> ranges) {
        this.ranges = ranges == null ? null : List.copyOf(ranges);
    }

    public static ExpresswayRanges unknown() {
        return UNKNOWN;
    }

    /**
     * guide 안내를 경로 순서대로 받아 고속도로 구간을 만든다.
     *
     * @param guides    (pointIndex, type) 목록
     * @param lastIndex 경로 마지막 좌표 인덱스. 진출 코드 없이 끝나면 여기까지로 본다
     */
    public static ExpresswayRanges fromGuides(List<Guide> guides, int lastIndex) {
        List<IndexRange> ranges = new ArrayList<>();
        Integer start = null;
        for (Guide guide : guides) {
            if (EXPRESSWAY_ENTRY.contains(guide.type())) {
                if (start == null) {
                    start = guide.pointIndex();
                }
            } else if (EXPRESSWAY_END.contains(guide.type()) && start != null) {
                ranges.add(new IndexRange(start, guide.pointIndex()));
                start = null;
            }
        }
        if (start != null) {
            ranges.add(new IndexRange(start, lastIndex));
        }
        return new ExpresswayRanges(ranges);
    }

    /** DB 에 저장한 문자열("208-4302,5120-5300")에서 복원한다. null 이면 정보 없음, 빈 문자열이면 고속도로 없음 */
    public static ExpresswayRanges decode(String encoded) {
        if (encoded == null) {
            return UNKNOWN;
        }
        List<IndexRange> ranges = new ArrayList<>();
        for (String token : encoded.split(",")) {
            if (token.isBlank()) {
                continue;
            }
            String[] bounds = token.trim().split("-");
            ranges.add(new IndexRange(Integer.parseInt(bounds[0]), Integer.parseInt(bounds[1])));
        }
        return new ExpresswayRanges(ranges);
    }

    /** DB 저장용 문자열. 정보 없음이면 null */
    public String encode() {
        if (ranges == null) {
            return null;
        }
        return String.join(",", ranges.stream().map(range -> range.from() + "-" + range.to()).toList());
    }

    public boolean isKnown() {
        return ranges != null;
    }

    /** 경로 거리(m) 기준으로 바꾼다. 경로보다 긴 인덱스는 경로 끝으로 자른다 */
    public Spans toSpans(RoutePath path) {
        if (ranges == null) {
            return Spans.UNKNOWN;
        }
        int last = path.size() - 1;
        List<double[]> spans = ranges.stream()
                .map(range -> new double[]{
                        path.offsetAtIndex(Math.min(range.from(), last)),
                        path.offsetAtIndex(Math.min(range.to(), last))})
                .toList();
        return new Spans(spans);
    }

    /** guide 안내 한 건 */
    public record Guide(int pointIndex, int type) {
    }

    /** path 인덱스 구간 [from, to] */
    public record IndexRange(int from, int to) {
    }

    /**
     * 출발지 기준 거리(m)로 나타낸 고속도로 구간과 판정.
     * 정보가 없으면 두 판정 모두 false 라서 아무것도 거르지 않는다.
     */
    public static final class Spans {
        public static final Spans UNKNOWN = new Spans(null);

        private final List<double[]> spans;

        private Spans(List<double[]> spans) {
            this.spans = spans;
        }

        /** 고속도로 구간 안쪽(양 끝에서 여유 이상 들어간 곳)을 지나는지 */
        public boolean clearlyOnExpressway(double offsetMeters) {
            return spans != null && spans.stream().anyMatch(span ->
                    span[0] + BOUNDARY_MARGIN_METERS <= offsetMeters && offsetMeters <= span[1] - BOUNDARY_MARGIN_METERS);
        }

        /** 어느 고속도로 구간에서도 여유보다 멀리 벗어난 곳을 지나는지 */
        public boolean clearlyOffExpressway(double offsetMeters) {
            return spans != null && spans.stream().noneMatch(span ->
                    span[0] - BOUNDARY_MARGIN_METERS <= offsetMeters && offsetMeters <= span[1] + BOUNDARY_MARGIN_METERS);
        }
    }
}
