package com.restspotfinder.domain.sleeparea.locator;

import com.restspotfinder.domain.route.geo.ExpresswayRanges;
import com.restspotfinder.domain.route.geo.RoutePath;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 경로에서 진입 가능한 졸음쉼터를 찾아 경로 진행 순서대로 정렬한다.
 * 휴게소와 같은 규칙(경로 진행 방위각과 진입 방위각 비교)을 쓴다.
 */
@Component
public class SleepAreaLocator {
    /**
     * 경로에서 이 거리 안에 있는 졸음쉼터만 후보로 본다.
     * 졸음쉼터는 본선 바로 옆에 붙어 있어 휴게소(500m)보다 좁게 잡는다.
     */
    public static final double SEARCH_RADIUS_METERS = 300;

    /** 도로 종류 정보가 없는 경로: 좌표와 진입 방향만으로 찾는다 */
    public List<SleepAreaOnRoute> locate(RoutePath path, Collection<SleepArea> sleepAreas) {
        return locate(path, ExpresswayRanges.Spans.UNKNOWN, sleepAreas);
    }

    /** @param expressways 경로의 고속도로 구간. 고속도로 졸음쉼터는 고속도로를 달리는 통과만 인정한다 */
    public List<SleepAreaOnRoute> locate(RoutePath path, ExpresswayRanges.Spans expressways, Collection<SleepArea> sleepAreas) {
        return sleepAreas.stream()
                .map(sleepArea -> firstAccessiblePass(path, expressways, sleepArea)
                        .map(pass -> new SleepAreaOnRoute(sleepArea, pass.offsetMeters())))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparingDouble(SleepAreaOnRoute::offsetMeters))
                .toList();
    }

    private Optional<RoutePath.Pass> firstAccessiblePass(RoutePath path, ExpresswayRanges.Spans expressways, SleepArea sleepArea) {
        return path.passesNear(sleepArea.getLatitude(), sleepArea.getLongitude(), SEARCH_RADIUS_METERS).stream()
                .filter(sleepArea::isAccessibleFrom)
                .filter(pass -> sleepArea.fitsRoad(pass, expressways))
                .findFirst();
    }
}
