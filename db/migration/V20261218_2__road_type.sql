-- 도로 종류(고속도로 / 일반도로)로 휴게소 접근 여부 판정 (docs/road-type-access.md)
--
-- 1) rest_area.road_type: 휴게소가 붙은 도로. 데이터 SQL(03 고속도로, 05 국도)도 같은 칼럼을 IF NOT EXISTS 로 만든다.
--    기존 행은 노선명이 고속도로 노선('…선', '…선(구간)')이면 '고속도로'로 채운다. 운영 DB의 기존 252곳은 모두 여기에 해당한다.
-- 2) route.expressway_ranges: 경로의 고속도로 구간(path 인덱스 쌍). 기존 경로는 NULL(정보 없음)로 두며, 그 경로는 지금처럼 동작한다.

ALTER TABLE rest_area ADD COLUMN IF NOT EXISTS road_type varchar(10);
COMMENT ON COLUMN rest_area.road_type IS '휴게소가 붙은 도로: 고속도로 | 일반도로(국도·지방도 등)';
UPDATE rest_area SET road_type = '고속도로' WHERE road_type IS NULL AND route_name ~ '선(\(.*\))?$';

ALTER TABLE route ADD COLUMN IF NOT EXISTS expressway_ranges text;
COMMENT ON COLUMN route.expressway_ranges IS '고속도로 구간(path 인덱스 쌍, 예: 208-4302,5120-5300). NULL = 정보 없음, 빈 문자열 = 고속도로 없음';
