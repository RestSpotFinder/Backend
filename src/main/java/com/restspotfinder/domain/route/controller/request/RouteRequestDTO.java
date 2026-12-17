package com.restspotfinder.domain.route.controller.request;

import com.restspotfinder.domain.route.enums.RouteOption;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@Getter
@Setter
@ToString
public class RouteRequestDTO {
    private String start;
    private String startName;
    private String goal;
    private String goalName;
    private int page = 1; // 기본값 설정
    private String waypoints;

    /**
     * Directions 5 요청 URI.
     * 경유지가 없으면 waypoints 파라미터를 아예 넣지 않고, 경유지 구분자(|) 등은 URL 인코딩한다.
     */
    public URI toDirectionsUri(String directionsUrl) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(directionsUrl)
                .queryParam("start", start)
                .queryParam("goal", goal);
        if (!isWaypointsEmpty()) {
            builder.queryParam("waypoints", waypoints);
        }
        return builder
                .queryParam("option", RouteOption.getOptionValues(page))
                .build()
                .encode()
                .toUri();
    }

    public boolean isWaypointsEmpty(){
        return waypoints == null || waypoints.isBlank();
    }
}
