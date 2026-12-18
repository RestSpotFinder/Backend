package com.restspotfinder.route.geo;

import com.restspotfinder.domain.route.geo.PolylineCodec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class PolylineCodecTest {
    @Test
    @DisplayName("공식 문서의 예제 좌표를 같은 문자열로 인코딩한다")
    void encodeReferenceExample() {
        Coordinate[] coordinates = {
                new Coordinate(-120.2, 38.5),
                new Coordinate(-120.95, 40.7),
                new Coordinate(-126.453, 43.252)
        };

        assertThat(PolylineCodec.encode(coordinates)).isEqualTo("_p~iF~ps|U_ulLnnqC_mqNvxq`@");
    }

    @Test
    @DisplayName("인코딩한 좌표를 디코딩하면 소수 다섯째 자리까지 같다")
    void roundTrip() {
        Coordinate[] coordinates = {
                new Coordinate(126.977969, 37.566535),
                new Coordinate(127.0276, 37.4979),
                new Coordinate(129.075642, 35.179554)
        };

        Coordinate[] decoded = PolylineCodec.decode(PolylineCodec.encode(coordinates));

        assertThat(decoded).hasSameSizeAs(coordinates);
        for (int i = 0; i < coordinates.length; i++) {
            assertThat(decoded[i].getX()).isCloseTo(coordinates[i].getX(), within(1e-5));
            assertThat(decoded[i].getY()).isCloseTo(coordinates[i].getY(), within(1e-5));
        }
    }

    @Test
    @DisplayName("빈 좌표 배열은 빈 문자열이 된다")
    void empty() {
        assertThat(PolylineCodec.encode(new Coordinate[0])).isEmpty();
        assertThat(PolylineCodec.decode("")).isEmpty();
    }

    @Test
    @DisplayName("중간에 끊긴 문자열은 예외를 던진다")
    void truncated() {
        assertThatThrownBy(() -> PolylineCodec.decode("_p~iF~ps|U_"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
