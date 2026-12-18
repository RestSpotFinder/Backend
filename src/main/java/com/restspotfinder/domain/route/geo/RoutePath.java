package com.restspotfinder.domain.route.geo;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.LineString;

import java.util.ArrayList;
import java.util.List;

/**
 * 경로(위경도 폴리라인)에 대한 기하 계산을 담당한다.
 * <p>
 * DB(PostGIS)를 거치지 않고 메모리에서 계산하므로 경로 전체를 쿼리 파라미터로 여러 번 보낼 필요가 없고,
 * DB 없이 단위 테스트할 수 있다.
 * <ul>
 *     <li>구간 길이: Haversine (출발지 기준 누적 거리)</li>
 *     <li>최근접점 탐색: 대상 좌표를 원점으로 한 국소 평면 근사 (반경 수 km 이내에서 오차 무시 가능)</li>
 * </ul>
 */
public final class RoutePath {
    private static final double EARTH_RADIUS_M = 6_371_008.8;
    /** 진행 방위각을 구할 때 최근접점 앞뒤로 살펴보는 거리 */
    private static final double HEADING_WINDOW_M = 150;

    private final double[] lats;
    private final double[] lngs;
    /** cumulative[i] = 출발지부터 i번째 꼭짓점까지의 거리(m) */
    private final double[] cumulative;
    private final double minLat, maxLat, minLng, maxLng;

    private RoutePath(double[] lats, double[] lngs) {
        if (lats.length != lngs.length || lats.length < 2) {
            throw new IllegalArgumentException("경로는 2개 이상의 좌표가 필요합니다.");
        }
        this.lats = lats;
        this.lngs = lngs;
        this.cumulative = new double[lats.length];

        double loLat = lats[0], hiLat = lats[0], loLng = lngs[0], hiLng = lngs[0];
        for (int i = 1; i < lats.length; i++) {
            cumulative[i] = cumulative[i - 1] + haversine(lats[i - 1], lngs[i - 1], lats[i], lngs[i]);
            loLat = Math.min(loLat, lats[i]);
            hiLat = Math.max(hiLat, lats[i]);
            loLng = Math.min(loLng, lngs[i]);
            hiLng = Math.max(hiLng, lngs[i]);
        }
        this.minLat = loLat;
        this.maxLat = hiLat;
        this.minLng = loLng;
        this.maxLng = hiLng;
    }

    /** JTS LineString (x = 경도, y = 위도) 으로부터 생성 */
    public static RoutePath from(LineString lineString) {
        Coordinate[] coordinates = lineString.getCoordinates();
        double[] lats = new double[coordinates.length];
        double[] lngs = new double[coordinates.length];
        for (int i = 0; i < coordinates.length; i++) {
            lats[i] = coordinates[i].getY();
            lngs[i] = coordinates[i].getX();
        }
        return new RoutePath(lats, lngs);
    }

    /** {위도, 경도} 쌍의 배열로부터 생성 */
    public static RoutePath ofLatLng(double[][] latLngs) {
        double[] lats = new double[latLngs.length];
        double[] lngs = new double[latLngs.length];
        for (int i = 0; i < latLngs.length; i++) {
            lats[i] = latLngs[i][0];
            lngs[i] = latLngs[i][1];
        }
        return new RoutePath(lats, lngs);
    }

    public double lengthMeters() {
        return cumulative[cumulative.length - 1];
    }

    public int size() {
        return lats.length;
    }

    /** 출발지부터 index 번째 좌표까지 경로를 따라 잰 거리(m) */
    public double offsetAtIndex(int index) {
        return cumulative[index];
    }

    /**
     * 경로가 주어진 좌표의 반경 안을 지나가는 '통과' 목록을 경로 순서대로 반환한다.
     * 왕복·순환 경로처럼 같은 지점을 여러 번 지나면 통과가 여러 개 나온다.
     */
    public List<Pass> passesNear(double lat, double lng, double radiusMeters) {
        List<Pass> passes = new ArrayList<>();
        if (isOutsideBounds(lat, lng, radiusMeters)) {
            return passes;
        }

        // 대상 좌표를 원점으로 하는 국소 평면 좌표 (x: 동쪽 m, y: 북쪽 m)
        double metersPerLat = Math.toRadians(1) * EARTH_RADIUS_M;
        double metersPerLng = metersPerLat * Math.cos(Math.toRadians(lat));

        boolean inRun = false;
        double bestDistance = Double.MAX_VALUE;
        double bestOffset = 0;

        double ax = (lngs[0] - lng) * metersPerLng;
        double ay = (lats[0] - lat) * metersPerLat;
        for (int i = 0; i < lats.length - 1; i++) {
            double bx = (lngs[i + 1] - lng) * metersPerLng;
            double by = (lats[i + 1] - lat) * metersPerLat;
            double dx = bx - ax;
            double dy = by - ay;
            double lengthSquared = dx * dx + dy * dy;

            if (lengthSquared > 0) {
                // 원점에서 선분 AB 까지의 최근접점 비율 t
                double t = Math.max(0, Math.min(1, -(ax * dx + ay * dy) / lengthSquared));
                double distance = Math.hypot(ax + t * dx, ay + t * dy);

                if (distance <= radiusMeters) {
                    if (!inRun || distance < bestDistance) {
                        bestDistance = distance;
                        bestOffset = cumulative[i] + t * (cumulative[i + 1] - cumulative[i]);
                    }
                    inRun = true;
                } else if (inRun) {
                    passes.add(toPass(lat, lng, bestOffset, bestDistance));
                    inRun = false;
                    bestDistance = Double.MAX_VALUE;
                }
            }
            ax = bx;
            ay = by;
        }
        if (inRun) {
            passes.add(toPass(lat, lng, bestOffset, bestDistance));
        }
        return passes;
    }

    /** 출발지에서 경로를 따라 offsetMeters 만큼 진행한 지점의 {위도, 경도} */
    public double[] pointAt(double offsetMeters) {
        double offset = Math.max(0, Math.min(lengthMeters(), offsetMeters));
        int lo = 0, hi = cumulative.length - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (cumulative[mid] <= offset) lo = mid;
            else hi = mid;
        }
        double segment = cumulative[hi] - cumulative[lo];
        double t = segment == 0 ? 0 : (offset - cumulative[lo]) / segment;
        return new double[]{
                lats[lo] + t * (lats[hi] - lats[lo]),
                lngs[lo] + t * (lngs[hi] - lngs[lo])
        };
    }

    /** offset 지점에서의 진행 방위각 (0 = 북, 90 = 동, 시계 방향) */
    public double headingAt(double offsetMeters) {
        double[] before = pointAt(offsetMeters - HEADING_WINDOW_M);
        double[] after = pointAt(offsetMeters + HEADING_WINDOW_M);
        return bearing(before[0], before[1], after[0], after[1]);
    }

    private Pass toPass(double lat, double lng, double offset, double distance) {
        double heading = headingAt(offset);
        double[] nearest = pointAt(offset);
        // 최근접점 → 대상 좌표 방위각이 진행 방향 기준 시계 방향 0~180° 이면 오른쪽
        double relative = normalize(bearing(nearest[0], nearest[1], lat, lng) - heading);
        boolean onRightSide = distance > 0 && relative > 0 && relative < 180;
        return new Pass(offset, distance, heading, onRightSide);
    }

    private boolean isOutsideBounds(double lat, double lng, double radiusMeters) {
        double latMargin = Math.toDegrees(radiusMeters / EARTH_RADIUS_M);
        double lngMargin = latMargin / Math.max(0.01, Math.cos(Math.toRadians(lat)));
        return lat < minLat - latMargin || lat > maxLat + latMargin
                || lng < minLng - lngMargin || lng > maxLng + lngMargin;
    }

    /** 두 방위각의 차이 (0 ~ 180) */
    public static double headingDifference(double a, double b) {
        double diff = normalize(a - b);
        return diff > 180 ? 360 - diff : diff;
    }

    private static double normalize(double degrees) {
        double normalized = degrees % 360;
        return normalized < 0 ? normalized + 360 : normalized;
    }

    static double haversine(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    static double bearing(double lat1, double lng1, double lat2, double lng2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLng = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dLng) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLng);
        return normalize(Math.toDegrees(Math.atan2(y, x)));
    }

    /**
     * 경로가 특정 지점 근처를 한 번 지나간 기록.
     *
     * @param offsetMeters   출발지부터 최근접점까지 경로를 따라 잰 거리
     * @param distanceMeters 경로와 대상 지점 사이의 최단 거리
     * @param headingDegrees 최근접점에서의 진행 방위각
     * @param onRightSide    대상 지점이 진행 방향의 오른쪽에 있는지
     */
    public record Pass(double offsetMeters, double distanceMeters, double headingDegrees, boolean onRightSide) {
    }
}
