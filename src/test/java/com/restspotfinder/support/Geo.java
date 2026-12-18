package com.restspotfinder.support;

import com.restspotfinder.domain.route.geo.RoutePath;

/** 테스트용 좌표 도우미: 기준점에서 동/북으로 몇 m 떨어진 좌표를 만든다. */
public final class Geo {
    public static final double BASE_LAT = 36.0;
    public static final double BASE_LNG = 127.0;
    private static final double METERS_PER_LAT = 111_195.0;
    private static final double METERS_PER_LNG = METERS_PER_LAT * Math.cos(Math.toRadians(BASE_LAT));

    private Geo() {
    }

    /** 기준점에서 동쪽으로 eastMeters, 북쪽으로 northMeters 떨어진 {위도, 경도} */
    public static double[] at(double eastMeters, double northMeters) {
        return new double[]{BASE_LAT + northMeters / METERS_PER_LAT, BASE_LNG + eastMeters / METERS_PER_LNG};
    }

    /** (east, north) 미터 좌표들을 순서대로 잇는 경로. 꼭짓점 사이는 100m 간격으로 채운다. */
    public static RoutePath path(double[]... eastNorthMeters) {
        java.util.List<double[]> points = new java.util.ArrayList<>();
        for (int i = 0; i < eastNorthMeters.length - 1; i++) {
            double[] from = eastNorthMeters[i];
            double[] to = eastNorthMeters[i + 1];
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(to[0] - from[0], to[1] - from[1]) / 100));
            for (int s = 0; s < steps; s++) {
                double t = (double) s / steps;
                points.add(at(from[0] + t * (to[0] - from[0]), from[1] + t * (to[1] - from[1])));
            }
        }
        double[] last = eastNorthMeters[eastNorthMeters.length - 1];
        points.add(at(last[0], last[1]));
        return RoutePath.ofLatLng(points.toArray(new double[0][]));
    }

    public static double[] en(double eastMeters, double northMeters) {
        return new double[]{eastMeters, northMeters};
    }
}
