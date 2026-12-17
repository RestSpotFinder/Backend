package com.restspotfinder.domain.route.enums;

/** 경로 좌표를 응답에 담는 형식 */
public enum PathFormat {
    /** {lat, lng} 객체 배열 (기존 웹 클라이언트 호환) */
    coordinates,
    /** Encoded Polyline 문자열 (정밀도 5). 응답 크기가 1/5 이하로 줄어든다 */
    polyline
}
