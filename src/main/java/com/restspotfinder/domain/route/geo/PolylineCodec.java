package com.restspotfinder.domain.route.geo;

import org.locationtech.jts.geom.Coordinate;

import java.util.ArrayList;
import java.util.List;

/**
 * Encoded Polyline Algorithm Format (정밀도 5) 인코더/디코더.
 * <p>
 * 좌표 배열을 {lat, lng} 객체 목록으로 내려보내면 경로 하나가 수백 KB 가 되지만,
 * 인코딩하면 좌표당 평균 4~6 바이트로 줄어든다. 지도 SDK 들이 표준으로 지원하는 형식이다.
 */
public final class PolylineCodec {
    private static final double PRECISION = 1e5;

    private PolylineCodec() {
    }

    /** JTS 좌표 (x = 경도, y = 위도) 배열을 인코딩한다. */
    public static String encode(Coordinate[] coordinates) {
        StringBuilder result = new StringBuilder(coordinates.length * 6);
        long previousLat = 0;
        long previousLng = 0;
        for (Coordinate coordinate : coordinates) {
            long lat = Math.round(coordinate.getY() * PRECISION);
            long lng = Math.round(coordinate.getX() * PRECISION);
            encodeValue(lat - previousLat, result);
            encodeValue(lng - previousLng, result);
            previousLat = lat;
            previousLng = lng;
        }
        return result.toString();
    }

    /** 인코딩된 문자열을 JTS 좌표 (x = 경도, y = 위도) 배열로 되돌린다. */
    public static Coordinate[] decode(String encoded) {
        List<Coordinate> coordinates = new ArrayList<>();
        int index = 0;
        long lat = 0;
        long lng = 0;
        while (index < encoded.length()) {
            long[] latResult = decodeValue(encoded, index);
            lat += latResult[0];
            long[] lngResult = decodeValue(encoded, (int) latResult[1]);
            lng += lngResult[0];
            index = (int) lngResult[1];
            coordinates.add(new Coordinate(lng / PRECISION, lat / PRECISION));
        }
        return coordinates.toArray(new Coordinate[0]);
    }

    private static void encodeValue(long value, StringBuilder result) {
        long shifted = value < 0 ? ~(value << 1) : value << 1;
        while (shifted >= 0x20) {
            result.append((char) ((0x20 | (shifted & 0x1f)) + 63));
            shifted >>= 5;
        }
        result.append((char) (shifted + 63));
    }

    /** @return {디코딩된 값, 다음 인덱스} */
    private static long[] decodeValue(String encoded, int start) {
        int index = start;
        long result = 0;
        int shift = 0;
        long chunk;
        do {
            if (index >= encoded.length()) {
                throw new IllegalArgumentException("잘못된 polyline 문자열입니다.");
            }
            chunk = encoded.charAt(index++) - 63;
            result |= (chunk & 0x1f) << shift;
            shift += 5;
        } while (chunk >= 0x20);
        long value = (result & 1) != 0 ? ~(result >> 1) : result >> 1;
        return new long[]{value, index};
    }
}
