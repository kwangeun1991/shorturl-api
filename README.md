# shorturl-api

단축 URL 생성·리다이렉트와 클릭 수 집계 API 입니다. Kotlin 으로 작성했습니다.

> 실무에서는 PHP(Laravel) 기반으로 단축 URL 생성 API 와 Redis 클릭 집계 + DB 배치 반영을 개발했습니다.
> 그때 다룬 문제를 Kotlin + Spring Boot 로 다시 구현한 개인 프로젝트입니다.
> 회사 코드와 데이터는 포함하지 않았고, 대상 도메인은 예시 도메인(example.com)입니다.

**기술**: Kotlin 2.4, Java 21, Spring Boot 4.2, Spring Data JPA·Redis, Spring Cache (Caffeine / Redis), MySQL 8.4, H2, Docker, GitHub Actions

## 다룬 문제와 처리

| 문제 | 처리 |
|---|---|
| **인기 링크의 행 락 경합** | 클릭마다 `UPDATE … click_count + 1` 을 하면 같은 행을 고치려는 요청이 줄을 섭니다. 리다이렉트 경로에서는 Redis `INCR` 만 하고, 스케줄러가 10초마다 링크당 한 번씩 `click_count + delta` 로 더합니다. (`ClickCounter`, `ClickFlusher`) |
| **집계 중 유실·중복** | Redis 구현은 `SPOP`(바뀐 코드) → `GETDEL`(값) 순서라, 그 사이·이후에 들어온 클릭은 이번 값에 포함되거나 다음 주기로 넘어갑니다. DB 반영이 실패하면 꺼낸 값을 카운터에 되돌립니다. 메모리 구현은 8스레드 16만 클릭을 동시에 넣으면서 계속 drain 해도 합계가 맞는지 테스트합니다. |
| **원자적 DB 반영** | 읽고-더하고-쓰지 않고 `UPDATE … SET click_count = click_count + :delta` 로 DB 에서 더합니다. 서버 여러 대가 동시에 반영해도 덮어써지지 않습니다. |
| **리다이렉트 경로의 DB 조회** | 원본 주소는 만든 뒤 바뀌지 않으므로 캐시합니다. 없는 코드는 캐시하지 않고, 코드 형식(Base62 7자리)이 아니면 DB 까지 가지 않고 404 로 끝냅니다. |
| **추측 가능한 코드** | DB id 를 Base62 로 바꾸면 번호를 올려 가며 남의 링크를 훑을 수 있습니다. `SecureRandom` 7자리(62^7 ≈ 3.5조)를 쓰고, 충돌은 유일 키 위반 시 새 코드로 다시 시도합니다. |
| **피싱·오픈 리다이렉트** | 허용 도메인(하위 도메인은 `.example.com` 형식)만 단축합니다. `https://example.com@evil.com` 처럼 계정 정보로 실제 접속지를 숨긴 URL, http(s) 외 스킴(`javascript:` 등)은 거부합니다. |
| **만료** | 기본 90일, 만료된 링크는 410 Gone 입니다. 시간은 `Clock` 빈으로 받아 테스트에서 옮겨 가며 확인합니다. |

## API

| 메서드 | 경로 | 설명 |
|---|---|---|
| POST | `/api/short-urls` | 생성 `{"url":"https://example.com/a","expiresInDays":30}` |
| GET | `/{code}` | 302 리다이렉트 (만료 410, 없음 404) |
| GET | `/api/short-urls/{code}/stats` | 클릭 수 (DB 반영분 + 반영 대기분) |

## 실행

준비물: Docker (JDK 를 설치하지 않아도 됩니다)

```bash
docker compose up -d --build        # MySQL + Redis + 앱 (http://localhost:8084)
bash scripts/smoke-test.sh          # 주요 시나리오 확인

curl -X POST localhost:8084/api/short-urls -H 'Content-Type: application/json' -d '{"url":"https://example.com/event"}'

./gradlew build                     # JDK 21 이 있을 때
./scripts/gradle-docker.ps1 build   # JDK 없이 Docker 안에서 (Windows PowerShell)
```

`./gradlew bootRun` 으로 단독 실행하면 H2 + 메모리 카운터로 동작하고, `docker` 프로파일은 MySQL + Redis 카운터를 씁니다.

## CI

`.github/workflows/ci.yml`: **test** (컴파일 + 테스트) → **smoke** (docker compose 로 MySQL·Redis 와 함께 기동 후 `scripts/smoke-test.sh`) → **image** (main 브랜치만 GHCR 에 이미지 push). Dependabot 이 의존성·Actions·베이스 이미지 업데이트를 매주 PR 로 올립니다.

## 확인한 결과 (2026-12-16, 로컬)

- 테스트 8개 통과
  - `ShortUrlApiTest`: 리다이렉트와 flush 후 DB 반영, 만료 410·없는 코드 404, 허용 외 도메인 400
  - `InMemoryClickCounterTest`: 동시 클릭 중 drain 유실 없음, 실패분 되돌리기
  - `UrlPolicyTest`: 허용·하위 도메인, 비슷한 이름 도메인, 계정 정보 위장 URL, 스킴, 길이
- smoke 테스트 통과 (MySQL 8.4, Redis 7.4): 생성 → 302 리다이렉트 3회 → 10초 주기 반영 후 MySQL `click_count = 3`, Redis 카운터 비워짐, 허용 외 도메인 400

## 남은 과제

- 생성 API 에 인증이 없습니다. 실제로는 내부 시스템만 호출하도록 API 키·사내망 제한을 둬야 합니다.
- Redis `INCR` 과 `SADD` 를 따로 호출해, 그 사이에 서버가 죽으면 해당 클릭이 다음 클릭 전까지 반영되지 않습니다. Lua 스크립트로 묶는 것을 검토 중입니다.
- 리다이렉트 응답 시간과 처리량은 아직 측정하지 않았습니다 (k6 부하 테스트 예정).
