package com.restspotfinder.route.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.restspotfinder.domain.route.dto.RouteResponse;
import com.restspotfinder.domain.route.entity.Route;
import com.restspotfinder.domain.route.enums.PathFormat;
import com.restspotfinder.domain.route.enums.RouteOption;
import com.restspotfinder.domain.route.geo.PolylineCodec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class RouteResponseTest {
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final Coordinate[] path = {
            new Coordinate(126.97797, 37.56654),
            new Coordinate(127.5, 36.5),
            new Coordinate(129.07564, 35.17955)
    };

    @Test
    @DisplayName("기본 형식은 좌표 배열을 내려주고 polyline 필드는 응답에서 빠진다")
    void coordinatesFormat() {
        JsonNode json = objectMapper.valueToTree(RouteResponse.from(route(), PathFormat.coordinates));

        assertThat(json.get("coordinates")).hasSize(3);
        assertThat(json.get("coordinates").get(0).get("lat").asDouble()).isEqualTo(37.56654);
        assertThat(json.get("coordinates").get(0).get("lng").asDouble()).isEqualTo(126.97797);
        assertThat(json.has("polyline")).isFalse();
        assertThat(json.get("distance").asText()).isEqualTo("396015");
        assertThat(json.get("optionText").asText()).isEqualTo("실시간 최적");
    }

    @Test
    @DisplayName("polyline 형식은 인코딩된 문자열만 내려주고 좌표 배열은 응답에서 빠진다")
    void polylineFormat() {
        JsonNode json = objectMapper.valueToTree(RouteResponse.from(route(), PathFormat.polyline));

        assertThat(json.has("coordinates")).isFalse();
        Coordinate[] decoded = PolylineCodec.decode(json.get("polyline").asText());
        assertThat(decoded).hasSize(3);
        for (int i = 0; i < path.length; i++) {
            assertThat(decoded[i].getX()).isCloseTo(path[i].getX(), within(1e-5));
            assertThat(decoded[i].getY()).isCloseTo(path[i].getY(), within(1e-5));
        }
    }

    private Route route() {
        return Route.builder()
                .routeId(1L)
                .searchId(2L)
                .distance("396015")
                .duration("15000000")
                .tollFare("20000")
                .fuelPrice("45000")
                .routeOption(RouteOption.optimal)
                .createdDate(LocalDateTime.of(2026, 12, 17, 9, 0))
                .lineString(new GeometryFactory().createLineString(path))
                .build();
    }
}
