package com.restspotfinder.domain.route.controller.request;

import com.restspotfinder.domain.route.enums.RouteOption;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@Getter
@Setter
@ToString
public class RouteRequestDTO {
    /** "경도,위도" 한 쌍 */
    private static final String POINT = "-?\\d{1,3}(\\.\\d+)?,-?\\d{1,2}(\\.\\d+)?";

    @NotBlank(message = "출발지(start)는 필수입니다.")
    @Pattern(regexp = POINT, message = "출발지(start)는 '경도,위도' 형식이어야 합니다.")
    private String start;
    private String startName;
    @NotBlank(message = "도착지(goal)는 필수입니다.")
    @Pattern(regexp = POINT, message = "도착지(goal)는 '경도,위도' 형식이어야 합니다.")
    private String goal;
    private String goalName;
    @Min(value = 1, message = "page 는 1 또는 2 여야 합니다.")
    @Max(value = 2, message = "page 는 1 또는 2 여야 합니다.")
    private int page = 1; // 기본값 설정
    /** "경도,위도" 를 | 로 이어 붙인 값, 최대 5개 */
    @Pattern(regexp = "^$|" + POINT + "(\\|" + POINT + "){0,4}",
            message = "경유지(waypoints)는 '경도,위도' 를 | 로 구분해 최대 5개까지 보낼 수 있습니다.")
    private String waypoints;

    /**
     * Directions 5 요청 URI.
     * 경유지가 없으면 waypoints 파라미터를 아예 넣지 않고, 경유지 구분자(|) 등은 URL 인코딩한다.
     */
    public URI toDirectionsUri(String directionsUrl) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(directionsUrl)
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
