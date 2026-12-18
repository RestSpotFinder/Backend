package com.restspotfinder.domain.restarea.locator;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.route.geo.RoutePath;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 경로에서 진입 가능한 휴게소를 찾아 경로 진행 순서대로 정렬한다.
 * <p>
 * 판별에 필요한 것은 경로 폴리라인과 휴게소 좌표·진입 방위각뿐이다.
 * IC 순번(weight)이나 노선명 매칭에 의존하지 않으므로 순환선, 같은 노선을 두 번 타는 경로,
 * 분기점에서 스쳐 가는 다른 노선의 휴게소도 같은 규칙으로 처리된다.
 */
@Component
public class RestAreaLocator {
    /** 경로에서 이 거리 안에 있는 휴게소만 후보로 본다 */
    public static final double SEARCH_RADIUS_METERS = 500;

    public List<RestAreaOnRoute> locate(RoutePath path, Collection<RestArea> restAreas) {
        return restAreas.stream()
                .map(restArea -> firstAccessiblePass(path, restArea)
                        .map(pass -> new RestAreaOnRoute(restArea, pass.offsetMeters(), pass.distanceMeters())))
                .flatMap(Optional::stream)
                .sorted(Comparator.comparingDouble(RestAreaOnRoute::offsetMeters))
                .toList();
    }

    private Optional<RoutePath.Pass> firstAccessiblePass(RoutePath path, RestArea restArea) {
        return path.passesNear(restArea.getLatitude(), restArea.getLongitude(), SEARCH_RADIUS_METERS).stream()
                .filter(restArea::isAccessibleFrom)
                .findFirst();
    }
}
