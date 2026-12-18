#!/usr/bin/env bash
# docker compose 로 띄운 서비스를 실제 MySQL·Redis 위에서 호출해 본다. CI 의 smoke 단계에서 쓴다.
#   docker compose up -d --build && bash scripts/smoke-test.sh
set -euo pipefail

BASE=http://localhost:8084
fail() { echo "FAIL: $*" >&2; exit 1; }

for _ in $(seq 1 90); do
  curl -fsS "$BASE/actuator/health" 2>/dev/null | grep -q '"UP"' && break
  sleep 2
done
curl -fsS "$BASE/actuator/health" | grep -q '"UP"' || fail "서비스가 기동되지 않았습니다"

echo "== 단축 URL 생성"
code=$(curl -fsS -X POST "$BASE/api/short-urls" -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com/smoke"}' | grep -o '"code":"[0-9A-Za-z]*"' | cut -d'"' -f4)
[ -n "$code" ] || fail "단축 URL 생성 실패"

echo "== 3번 접속 → 302 리다이렉트, 통계는 DB 반영분 + Redis 대기분 합계"
for _ in 1 2 3; do
  status=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/$code")
  [ "$status" = "302" ] || fail "리다이렉트 상태 코드 $status"
done
curl -fsS "$BASE/api/short-urls/$code/stats" | grep -q '"clickCount":3' || fail "클릭 수 집계 이상"

echo "== 10초 주기 반영 후 MySQL 에 클릭 수가 들어가고 Redis 카운터는 비워짐"
sleep 12
db=$(docker compose exec -T mysql mysql -N -uapp -papp shorturl -e "SELECT click_count FROM short_url WHERE code='$code'" 2>/dev/null)
[ "$db" = "3" ] || fail "DB 반영 값 $db"
docker compose exec -T redis redis-cli EXISTS "shorturl:click:$code" | grep -q '^0$' || fail "반영 후에도 Redis 카운터가 남아 있음"

echo "== 허용하지 않은 도메인은 400"
status=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE/api/short-urls" -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com@evil.com/login"}')
[ "$status" = "400" ] || fail "허용 외 도메인 응답 코드 $status"

echo "smoke 테스트 통과"
