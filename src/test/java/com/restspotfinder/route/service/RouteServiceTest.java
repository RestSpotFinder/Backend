package com.restspotfinder.route.service;

import com.restspotfinder.domain.apicount.error.ApiCountErrorCode;
import com.restspotfinder.domain.apicount.service.ApiCountService;
import com.restspotfinder.domain.route.controller.request.RouteRequestDTO;
import com.restspotfinder.domain.route.error.RouteErrorCode;
import com.restspotfinder.domain.route.repository.RouteRepository;
import com.restspotfinder.domain.route.service.NaverRouteService;
import com.restspotfinder.domain.route.service.RouteRecorder;
import com.restspotfinder.domain.route.service.RouteService;
import com.restspotfinder.domain.search.repository.SearchRepository;
import com.restspotfinder.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class RouteServiceTest {
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private SearchRepository searchRepository;
    @Mock
    private NaverRouteService naverRouteService;
    @Mock
    private ApiCountService apiCountService;
    @Mock
    private RouteRecorder routeRecorder;
    @InjectMocks
    private RouteService routeService;

    @Test
    @DisplayName("한도 확인 → 네이버 호출 → 저장 순서로 진행한다")
    void order() {
        RouteRequestDTO request = new RouteRequestDTO();
        given(naverRouteService.getRouteData(request)).willReturn(List.of());

        routeService.create(request);

        InOrder inOrder = inOrder(apiCountService, naverRouteService, routeRecorder);
        inOrder.verify(apiCountService).checkRouteSearchCount(any());
        inOrder.verify(naverRouteService).getRouteData(request);
        inOrder.verify(routeRecorder).record(request, List.of());
    }

    @Test
    @DisplayName("한도를 넘으면 네이버 API 를 호출하지 않는다")
    void limitExceeded() {
        willThrow(new BusinessException(ApiCountErrorCode.ROUTE_API_CALL_LIMIT_EXCEEDED))
                .given(apiCountService).checkRouteSearchCount(any());

        assertThatThrownBy(() -> routeService.create(new RouteRequestDTO())).isInstanceOf(BusinessException.class);

        verifyNoInteractions(naverRouteService, routeRecorder);
    }

    @Test
    @DisplayName("네이버 호출이 실패하면 아무것도 저장하지 않는다")
    void naverFailure() {
        RouteRequestDTO request = new RouteRequestDTO();
        given(naverRouteService.getRouteData(request)).willThrow(new BusinessException(RouteErrorCode.EXTERNAL_API_ERROR));

        assertThatThrownBy(() -> routeService.create(request)).isInstanceOf(BusinessException.class);

        verifyNoInteractions(routeRecorder, routeRepository, searchRepository);
    }
}
