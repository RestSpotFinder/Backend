package com.restspotfinder.route.compare;

import com.restspotfinder.domain.route.geo.RoutePath;

import java.util.ArrayList;
import java.util.List;

/** 두 길찾기 결과를 비교하는 계산 (네이버·카카오 비교 테스트용) */
public final class RouteComparison {
    /** 이 거리 안이면 같은 길로 본다. 고속도로 양방향 차로 간격과 좌표 오차를 감안한 값 */
    public static final double SAME_ROAD_TOLERANCE_M = 100;
    /** 겹침 비율을 잴 때 경로 위에서 점을 뽑는 간격 */
    public static final double SAMPLE_STEP_M = 200;

    private RouteComparison() {
    }

    /** other 경로를 따라 일정 간격으로 뽑은 점 중 base 경로 가까이에 있는 점의 비율 (0~1) */
    public static double overlapRatio(RoutePath base, RoutePath other) {
        int samples = 0;
        int near = 0;
        for (double offset = 0; offset <= other.lengthMeters(); offset += SAMPLE_STEP_M) {
            double[] point = other.pointAt(offset);
            samples++;
            if (!base.passesNear(point[0], point[1], SAME_ROAD_TOLERANCE_M).isEmpty()) {
                near++;
            }
        }
        return samples == 0 ? 0 : (double) near / samples;
    }

    /** 두 휴게소 목록의 공통·한쪽에만 있는 항목. 순서는 각 목록의 경로 순서를 따른다 */
    public static RestAreaDiff restAreaDiff(List<String> naver, List<String> kakao) {
        List<String> common = new ArrayList<>(naver);
        common.retainAll(kakao);
        List<String> onlyNaver = new ArrayList<>(naver);
        onlyNaver.removeAll(kakao);
        List<String> onlyKakao = new ArrayList<>(kakao);
        onlyKakao.removeAll(naver);
        return new RestAreaDiff(List.copyOf(common), List.copyOf(onlyNaver), List.copyOf(onlyKakao));
    }

    public record RestAreaDiff(List<String> common, List<String> onlyNaver, List<String> onlyKakao) {
        public boolean same() {
            return onlyNaver.isEmpty() && onlyKakao.isEmpty();
        }
    }
}
