-- 주유소별 마지막 갱신 시각
--
-- 그동안 FuelService 는 API 응답에 들어 있는 행만 덮어쓰고, 응답에서 빠진 행은 그대로 두었다.
-- 그래서 API 에서 사라진 주유소의 예전 가격이 상세 화면에 계속 나갔다.
--
-- 이제 갱신할 때마다 응답에 들어 있던 주유소에만 updated_at 을 찍는다.
-- 상세 응답은 updated_at 이 없거나 3일(FuelStation.STALE_AFTER)보다 오래된 주유소의 가격을 비워 보낸다.

ALTER TABLE fuel_station ADD COLUMN IF NOT EXISTS updated_at timestamp(6);

-- 기존 행은 마지막 성공 갱신 시각으로 채운다. 비워 두면 다음 갱신(매일 09:00) 전까지 모든 가격이 사라진다.
UPDATE fuel_station
SET updated_at = (SELECT max(update_started_at) FROM fuel_update_history WHERE is_success)
WHERE updated_at IS NULL;

-- 2026-03-05 운영 덤프에도, 2026-12-18 API 응답에도 없는 주유소. 바로 가격을 숨긴다.
-- 덕평(강릉)·마장복합(하)·행담도(서울)는 휴게소 5, 266, 144 에 연결돼 있다 (data/fuel_price_check/README.md).
-- API 에 다시 나타나면 다음 갱신 때 updated_at 이 채워진다.
UPDATE fuel_station
SET updated_at = NULL
WHERE service_area_code IN ('B00157', 'B00171', 'B00176', 'B00188');
