package com.restspotfinder.alldata;

import com.restspotfinder.domain.restarea.entity.RestArea;
import com.restspotfinder.domain.sleeparea.domain.SleepArea;
import com.restspotfinder.support.AreaFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.restspotfinder.support.AreaFixtures.blank;
import static com.restspotfinder.support.AreaFixtures.label;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 전체 휴게소(고속도로 280 + 국도·지방도 494)와 졸음쉼터 373곳의 데이터가 판정 로직의 전제를 지키는지 확인한다.
 * 실패 메시지에는 어긋난 곳의 id 와 이름을 모두 적는다.
 */
class AreaDataIntegrityTest {
    /** 남한 범위 (제주·울릉·독도 포함) */
    private static final double MIN_LAT = 33.0, MAX_LAT = 38.7, MIN_LNG = 124.5, MAX_LNG = 131.0;
    /** 앱이 '…선'으로 끝나는 노선명에 '고속도로'를 붙이므로 고속도로만 이 형식이어야 한다 */
    private static final Pattern EXPRESSWAY_ROUTE_NAME = Pattern.compile(".+선(\\(.*\\))?$");
    private static final Pattern DIRECTION_SUFFIX = Pattern.compile("(.+)\\((.+)\\)$");

    /**
     * 진입 방위각이 없는 고속도로 단방향 휴게소. 오른쪽 규칙으로만 판정된다.
     * 새 휴게소를 넣을 때 방위각을 빠뜨리면 이 목록과 달라져 실패한다.
     */
    private static final Set<Long> EXPRESSWAY_WITHOUT_BEARING = Set.of(
            128L, 161L, 162L,                    // 양주, 의정부(구리), 별내(포천): DB 좌표가 실제 위치와 다름 (V20261218 마이그레이션 주석)
            279L, 280L, 282L, 283L, 285L,        // 2026 신규 휴게소 (rest_area_update 01·02): 방위각 미지정 (284 서부산(순천)은 03 에서 282°)
            287L, 288L, 289L, 290L, 291L, 292L, 293L);

    private static double meters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * 6_371_008.8 * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    private static int bearingDifference(int a, int b) {
        int diff = Math.abs(a - b) % 360;
        return diff > 180 ? 360 - diff : diff;
    }

    private static boolean insideKorea(double lat, double lng) {
        return lat > MIN_LAT && lat < MAX_LAT && lng > MIN_LNG && lng < MAX_LNG;
    }

    @Nested
    @DisplayName("휴게소")
    class RestAreas {
        private final List<RestArea> restAreas = AreaFixtures.restAreas();

        @Test
        @DisplayName("전체 774곳: 고속도로 280, 일반도로 494")
        void counts() {
            Map<String, Long> byRoadType = restAreas.stream()
                    .collect(Collectors.groupingBy(r -> String.valueOf(r.getRoadType()), Collectors.counting()));

            assertThat(restAreas).hasSize(774);
            assertThat(byRoadType).containsExactlyInAnyOrderEntriesOf(Map.of(
                    RestArea.ROAD_TYPE_EXPRESSWAY, 280L, RestArea.ROAD_TYPE_GENERAL, 494L));
        }

        @Test
        @DisplayName("id 가 겹치지 않고 이름이 비어 있지 않다")
        void idsAndNames() {
            assertThat(restAreas).extracting(RestArea::getRestAreaId).doesNotHaveDuplicates();
            assertThat(restAreas).filteredOn(r -> blank(r.getName())).isEmpty();
        }

        @Test
        @DisplayName("좌표가 모두 남한 안에 있다")
        void coordinatesInsideKorea() {
            assertThat(restAreas).filteredOn(r -> !insideKorea(r.getLatitude(), r.getLongitude()))
                    .extracting(AreaFixtures::label).isEmpty();
        }

        @Test
        @DisplayName("진입 방위각은 0~359 이고, 양방향 휴게소에는 방위각이 없다")
        void bearings() {
            assertThat(restAreas).filteredOn(r -> r.getAccessBearing() != null
                            && (r.getAccessBearing() < 0 || r.getAccessBearing() > 359))
                    .extracting(AreaFixtures::label).isEmpty();
            assertThat(restAreas).filteredOn(r -> RestArea.BOTH_DIRECTIONS.equals(r.getRouteDirection()) && r.getAccessBearing() != null)
                    .extracting(AreaFixtures::label).isEmpty();
        }

        @Test
        @DisplayName("도로 종류는 '고속도로' 또는 '일반도로'이고 노선명 형식과 맞는다")
        void roadTypeMatchesRouteName() {
            assertThat(restAreas).filteredOn(r -> !RestArea.ROAD_TYPE_EXPRESSWAY.equals(r.getRoadType())
                            && !RestArea.ROAD_TYPE_GENERAL.equals(r.getRoadType()))
                    .extracting(AreaFixtures::label).isEmpty();
            assertThat(restAreas).filteredOn(r -> RestArea.ROAD_TYPE_EXPRESSWAY.equals(r.getRoadType())
                            && !EXPRESSWAY_ROUTE_NAME.matcher(String.valueOf(r.getRouteName())).matches())
                    .extracting(AreaFixtures::label).isEmpty();
            assertThat(restAreas).filteredOn(r -> RestArea.ROAD_TYPE_GENERAL.equals(r.getRoadType())
                            && r.getRouteName() != null && EXPRESSWAY_ROUTE_NAME.matcher(r.getRouteName()).matches())
                    .extracting(AreaFixtures::label).isEmpty();
        }

        @Test
        @DisplayName("방위각 없는 고속도로 단방향 휴게소는 알려진 16곳뿐이다")
        void expresswayWithoutBearing() {
            List<Long> withoutBearing = restAreas.stream()
                    .filter(r -> RestArea.ROAD_TYPE_EXPRESSWAY.equals(r.getRoadType()))
                    .filter(r -> !RestArea.BOTH_DIRECTIONS.equals(r.getRouteDirection()))
                    .filter(r -> r.getAccessBearing() == null)
                    .map(RestArea::getRestAreaId)
                    .toList();

            assertThat(withoutBearing).containsExactlyInAnyOrderElementsOf(EXPRESSWAY_WITHOUT_BEARING);
        }

        @Test
        @DisplayName("같은 이름의 휴게소가 100m 안에 두 번 들어가 있지 않다")
        void noDuplicateRows() {
            List<String> duplicates = new ArrayList<>();
            for (int i = 0; i < restAreas.size(); i++) {
                for (int j = i + 1; j < restAreas.size(); j++) {
                    RestArea a = restAreas.get(i);
                    RestArea b = restAreas.get(j);
                    if (a.getName().equals(b.getName())
                            && meters(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude()) < 100) {
                        duplicates.add(label(a) + " = " + label(b));
                    }
                }
            }
            assertThat(duplicates).isEmpty();
        }

        @Test
        @DisplayName("1km 안에 마주 보는 'X(갑)'·'X(을)' 휴게소는 진입 방위각이 100° 이상 차이 난다")
        void facingPairsHaveOppositeBearings() {
            List<String> suspicious = new ArrayList<>();
            for (int i = 0; i < restAreas.size(); i++) {
                for (int j = i + 1; j < restAreas.size(); j++) {
                    RestArea a = restAreas.get(i);
                    RestArea b = restAreas.get(j);
                    Matcher ma = DIRECTION_SUFFIX.matcher(a.getName());
                    Matcher mb = DIRECTION_SUFFIX.matcher(b.getName());
                    if (a.getAccessBearing() == null || b.getAccessBearing() == null || !ma.matches() || !mb.matches()) {
                        continue;
                    }
                    boolean pair = ma.group(1).equals(mb.group(1)) && !ma.group(2).equals(mb.group(2))
                            && meters(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude()) < 1_000;
                    if (pair && bearingDifference(a.getAccessBearing(), b.getAccessBearing()) < 100) {
                        suspicious.add(label(a) + " " + a.getAccessBearing() + "° / " + label(b) + " " + b.getAccessBearing() + "°");
                    }
                }
            }
            assertThat(suspicious).isEmpty();
        }
    }

    @Nested
    @DisplayName("졸음쉼터")
    class SleepAreas {
        private final List<SleepArea> sleepAreas = AreaFixtures.sleepAreas();

        @Test
        @DisplayName("전체 373곳 중 방향이 확인된 288곳만 조회 대상이다")
        void counts() {
            assertThat(sleepAreas).hasSize(373);
            assertThat(sleepAreas).filteredOn(SleepArea::isDirectionConfirmed).hasSize(288);
            assertThat(sleepAreas).extracting(SleepArea::getSleepAreaId).doesNotHaveDuplicates();
        }

        @Test
        @DisplayName("좌표가 남한 안에 있고, 방향이 확인된 곳은 모두 진입 방위각(0~359)이 있다")
        void coordinatesAndBearings() {
            assertThat(sleepAreas).filteredOn(s -> !insideKorea(s.getLatitude(), s.getLongitude()))
                    .extracting(AreaFixtures::label).isEmpty();
            assertThat(sleepAreas).filteredOn(s -> s.isDirectionConfirmed() && s.getAccessBearing() == null)
                    .extracting(AreaFixtures::label).isEmpty();
            assertThat(sleepAreas).filteredOn(s -> s.getAccessBearing() != null
                            && (s.getAccessBearing() < 0 || s.getAccessBearing() > 359))
                    .extracting(AreaFixtures::label).isEmpty();
        }

        @Test
        @DisplayName("도로종류는 '고속국도' 또는 '미분류'다")
        void routeTypes() {
            assertThat(sleepAreas).extracting(SleepArea::getRouteType).containsOnly(SleepArea.EXPRESSWAY_ROUTE_TYPE, "미분류");
        }

        @Test
        @DisplayName("같은 이름·같은 방향의 졸음쉼터가 50m 안에 두 번 들어가 있지 않다")
        void noDuplicateRows() {
            List<String> duplicates = new ArrayList<>();
            for (int i = 0; i < sleepAreas.size(); i++) {
                for (int j = i + 1; j < sleepAreas.size(); j++) {
                    SleepArea a = sleepAreas.get(i);
                    SleepArea b = sleepAreas.get(j);
                    if (a.getSleepAreaName().equals(b.getSleepAreaName())
                            && String.valueOf(a.getRouteDirection()).equals(String.valueOf(b.getRouteDirection()))
                            && meters(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude()) < 50) {
                        duplicates.add(label(a) + " = " + label(b));
                    }
                }
            }
            assertThat(duplicates).isEmpty();
        }

        @Test
        @DisplayName("졸음쉼터와 휴게소가 50m 안에 겹치지 않는다 (같은 시설을 두 번 넣지 않았다)")
        void notOverlappingRestAreas() {
            List<String> overlaps = new ArrayList<>();
            for (SleepArea s : sleepAreas) {
                for (RestArea r : AreaFixtures.restAreas()) {
                    if (meters(s.getLatitude(), s.getLongitude(), r.getLatitude(), r.getLongitude()) < 50) {
                        overlaps.add(label(s) + " ~ " + label(r));
                    }
                }
            }
            assertThat(overlaps).isEmpty();
        }
    }
}
