package com.restspotfinder.domain.search.entity;

import com.restspotfinder.domain.route.collection.Routes;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.search.enums.SearchType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;


@Entity
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Search {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long searchId;
    @Enumerated(EnumType.STRING)
    private SearchType type; // ex) recent, route
    private String startName;
    private String goalName;
    private LocalDateTime createdAt;

    public static Search fromRequestDTO(RouteRequestDTO routeRequestDTO){
        return Search.builder()
                .type(SearchType.route)
                .startName(routeRequestDTO.getStartName())
                .goalName(routeRequestDTO.getGoalName())
                .createdAt(LocalDateTime.now())
                .build();
    }

    /** 최근 검색 목록에서 이전 경로를 다시 열어본 기록 */
    public static Search fromRecent(Routes routes){
        return Search.builder()
                .type(SearchType.recent)
                .startName(routes.getStartName())
                .goalName(routes.getGoalName())
                .createdAt(LocalDateTime.now())
                .build();
    }
}