# 부하테스트 (K6)

pairing 도메인의 `GET /api/v1/pairings/recommendations`와 gathering 도메인의 모임 참여, 분담금 조회를 대상으로 한 K6 부하테스트 스크립트다. 도구 선정 근거와 1차 범위 결정은 `.claude/skills/testing/SKILL.md`의 "부하테스트" 절(이슈 #70)에 있다.

로컬에서는 콘솔 요약으로 결과를 확인한다. dev에서는 k6 VM에서 실행하고, 결과를 서버 지표와 같은 Grafana Cloud로 보낸다(이슈 #196). 절차는 아래 "dev에서 실행하고 결과 보내기"에 있다.

## 사전 준비

- [K6 설치](https://grafana.com/docs/k6/latest/set-up/install-k6/) (`brew install k6`)
- Symphonia 서버 기동. `spring-boot-docker-compose`가 `compose.yaml`(PostgreSQL, Redis)을 자동으로 띄우므로 별도 `docker compose up`은 필요 없다. Gradle은 `.env`를 읽지 않는다. 먼저 `.env`를 셸 환경변수로 불러온다. 그렇지 않으면 `JWT_SECRET`이 치환되지 않아 `WeakKeyException`으로 기동에 실패한다.

  ```bash
  set -a; source .env; set +a
  ./gradlew bootRun
  ```

  서버가 기동하면 Flyway 마이그레이션 시드로 Drink·Anju 카탈로그가 채워진다. 실제 규모로 측정하려면 같은 셸에서 `./gradlew importCatalog`로 BJCP와 X-Wines 음료를 적재한다. `RECOMMEND`는 인증이 필요 없는 `permitAll` 엔드포인트라 별도 로그인 준비는 필요 없다.

## 실행

```bash
k6 run k6/recommend.js
```

서버가 기본 포트(8080)가 아니거나 dev 환경을 대상으로 하려면 `BASE_URL`을 넘긴다.

```bash
k6 run -e BASE_URL=https://dev.symphonia.example.com k6/recommend.js
```

## 결과 확인

K6는 실행이 끝나면 `http_req_duration`, `http_req_failed` 등 기본 지표와 `thresholds` 통과 여부를 콘솔에 요약해서 보여준다. 기준선을 파일로 남기려면 `--summary-export`를 추가한다.

```bash
k6 run --summary-export=k6/results/recommend-baseline.json k6/recommend.js
```

`k6/results/`는 실행 시점마다 값이 달라지는 산출물이라 저장소에 커밋하지 않는다.

## 시나리오

- `relationshipType`, `moodType`을 무작위로 섞는다. `moodType`은 선택 입력이라 넣지 않은 요청도 섞는다.
- `attendeeConstraints`, `attendeeAllergies`는 0~2개를 무작위로 골라 섞는다.
- 요청 사이에 `sleep`(think-time)을 두지 않는다. 실제 사용자 트래픽보다 VU당 요청 빈도가 높게 나오지만, 엔드포인트가 낼 수 있는 최대 처리량 기준으로 기준선을 잡기 위한 의도다.
- `isAdultConfirmed`는 항상 `true`로 고정한다. 이 값이 없거나 `false`인 실패 케이스는 JUnit 테스트(`PairingControllerTest`)가 이미 검증하고 있어 부하테스트 범위에서는 다루지 않는다.

## Threshold

| 지표 | 기준 | 비고 |
|---|---|---|
| `http_req_failed` | `rate < 1%` | |
| `http_req_duration` | `p(95) < 300ms`, `p(99) < 800ms` | 목표값이다. dev 측정값은 아직 미달이다 |
| `empty_recommendation_rate` | `rate < 5%` | 200 응답이면서 추천 결과가 비어 있는 비율(커스텀 지표) |

## 모임 참여와 분담금 조회 (`gathering.js`)

`POST /api/v1/participants`와 `GET /api/v1/shares`를 같은 모임들에 동시에 요청한다(이슈 #125). 두 API는 모임을 읽을 때 참여자 전원의 이름과 휴대폰을 복호화한다. 참여자가 늘어나는 동안 응답 시간이 기준을 넘으면 `architecture` 스킬 `gathering.md`의 참여자 전체 복호화 결정을 재검토한다.

모임 열기에는 회원 JWT가 필요하다. 로그인은 소셜 SDK 토큰이 있어야 해서, setup에서 서버와 같은 `JWT_SECRET`으로 액세스 토큰을 직접 서명한다. 서버를 띄운 셸에서 `.env`를 불러왔다면 같은 셸에서 실행한다. 참여 요청에는 구글 ID 토큰도 필요하므로 먼저 아래 "구글 ID 토큰"의 준비를 마친다.

```bash
k6 run -e JWT_SECRET="$JWT_SECRET" k6/gathering.js
```

- setup은 모임 31개를 열고 모임마다 10명을 참여시킨다. 모임장이 첫 참여자를 결제자로 지정해 10명 전원의 정산 건을 기록한다.
- `join` 시나리오는 1분 동안 초당 5건씩, 약 300건의 참여를 모임에 돌아가며 보낸다. 끝나면 대부분의 모임이 상한인 20명이다.
- `shares` 시나리오는 1분 동안 초당 50건씩, 결제자를 뺀 참여자의 링크 토큰으로 분담금을 조회한다. 두 시나리오가 같은 시간 동안 실행되어 조회는 모두 참여자가 늘어나는 동안 일어난다.
- 두 요청률은 앱이 포화하지 않는 값이다(이슈 #263). dev에서 조회를 초당 25, 50, 75건으로 재 보니 모두 DB 커넥션 대기가 없었고, 50건의 앱 VM CPU는 평균 18%, 최대 29%였다. `-e JOIN_RATE=`와 `-e SHARES_RATE=`로 바꾼다. 참여 요청률을 바꾸면 모임 수도 함께 바뀐다.
- "dev 기준선"과 "dev 전후 비교"의 `gathering.js` 값은 모임 1개에 VU 20개로 쉬지 않고 조회하던 시나리오의 값이라, 지금 시나리오의 값과 비교하지 않는다.
- 실행할 때마다 새 모임을 연다. 모임은 생성 29일 뒤 파기 대상이 되므로(#128) 측정 데이터를 따로 지우지 않는다.

| 지표 | 기준 | 비고 |
|---|---|---|
| `http_req_failed` | 시나리오별 `rate < 1%` | |
| `http_req_duration{scenario:join}` | `p(95) < 500ms` | 참여는 암호화와 HMAC 계산이 더해진다 |
| `dropped_iterations` | 시나리오별 `count == 0` | VU가 모자라 도착한 요청이 빠지면 측정을 실패로 본다 |
| `http_req_duration{scenario:shares}` | `p(95) < 300ms`, `p(99) < 800ms` | `recommend.js`와 같은 기준이다 |
| `checks{scenario:shares}` | `rate == 1` | 결제자 묶음이 하나가 아니면 측정을 실패로 본다 |

## 모임 참여 스파이크 (`gathering-join-spike.js`)

카카오톡 방에 공유된 모임 링크로 참여 요청(`POST /api/v1/participants`)이 한꺼번에 몰리는 경우를 재현한다(이슈 #129). 참여 요청은 `X-Join-Token` 헤더로 인증 없이 들어오고, 같은 모임의 참여는 모임 행 잠금으로 한 줄로 처리된다.

prod와 같은 사양의 dev에서만 실행한다. 로컬 결과는 임계값의 근거로 쓰지 않고, 스크립트가 끝까지 도는지 확인하는 데만 쓴다. 모임 열기에 회원 JWT가 필요하므로 서버와 같은 `JWT_SECRET`을 넘기고, 참여 요청에는 구글 ID 토큰이 필요하므로 아래 "구글 ID 토큰"을 따른다. dev에서는 `loadgen.sh run`이 이 값들을 모두 채운다.

```bash
k6 run -e BASE_URL=https://dev.symphonia.example.com -e JWT_SECRET="$JWT_SECRET" k6/gathering-join-spike.js
```

- setup은 모임을 열고 참여자 15명을 채운다. 남은 자리가 5개이고, 스파이크가 시작하자마자 요청이 몰려 그 자리를 두고 서로 다른 휴대폰의 참여가 동시에 경합한다. 나머지 요청은 상한에 막힌다.
- `spike` 시나리오는 처음부터 정점(기본 초당 200건)으로 시작해 30초 유지한 뒤, 5초 동안 초당 5건으로 내리고 10초 더 이어 간다. 정점은 `-e PEAK_RATE=`로 바꾼다. 평소 요청을 먼저 보내면 남은 자리가 정점 전에 차서 경합이 사라진다.
- 상한에 막힌 400(`GATHERING_PARTICIPANT_COUNT_EXCEEDS_LIMIT`)은 기대 응답이라 실패로 세지 않는다.
- 끝나면 teardown에서 모임장이 참여자 수를 읽어 상한 초과 여부를 판정한다.

| 지표 | 기준 | 비고 |
|---|---|---|
| `http_req_failed` | `rate < 1%` | 201, 400, 200 밖의 응답(5xx 등)만 센다 |
| `http_req_duration{expected_response:true}` | `p(95) < 1000ms`, `p(99) < 2000ms` | 목표값이다. 변경 후 dev 측정값은 목표 안이다 |
| `http_req_duration{status:201}` | `p(95) < 1000ms` | 참여에 성공한 요청만 본다. 남은 자리가 5개라 표본이 적으므로 최댓값에 가깝다 |
| `dropped_iterations` | `count == 0` | VU가 모자라 도착한 요청이 빠지면 측정을 실패로 본다 |
| `participants_within_limit` | `rate == 1` | 참여자가 20명을 넘지 않는다 |
| `participants_at_limit` | `rate == 1` | 요청이 남은 자리보다 훨씬 많으므로 정확히 20명이다 |
| `rejected_for_other_reason` | `rate == 0` | 400이 상한 초과가 아닌 다른 이유로 거절된 요청이 없다 |

## 스트레스 (`recommend-stress.js`, `gathering-join-stress.js`)

초당 도착하는 요청 수를 단계마다 올려, 목표를 지키는 한계를 찾는다(이슈 #257). 단계마다 시나리오가 따로라 요약에 `scenario:rate_<초당 요청 수>`별 값이 남는다. 모든 임계값을 통과한 마지막 단계를 한계로 기록한다. prod와 같은 사양의 dev에서만 실행한다.

| 스크립트 | 대상 | 단계(req/s) | 단계별 임계값 |
|---|---|---|---|
| `recommend-stress.js` | 추천. 요청 구성은 `recommend.js`와 같다 | 25, 50, 75, 100, 125, 150 | `p(95) < 300ms`, `p(99) < 800ms`, 오류율 1% 미만, 누락 0건 |
| `gathering-join-stress.js` | 참여에 성공하는 요청. 요청 구성은 `gathering.js`와 같다 | 10, 20, 40, 60, 80, 100 | `p(95) < 1000ms`, 오류율 1% 미만, 누락 0건 |

- 한 단계는 60초이고 단계 사이에 10초를 쉰다. `-e STEPS=25,50`과 `-e STEP_SECONDS=30`으로 바꾼다.
- 오류율이 10%를 넘으면 남은 단계를 실행하지 않고 멈춘다.
- `gathering-join-stress.js`의 setup은 단계에 필요한 모임을 미리 연다(기본값에서 936개). 단계 안의 요청은 그 단계의 모임에 돌아가며 보내므로, 단계마다 참여자 수 분포가 같다. 기본값을 끝까지 돌리면 참여자 약 1만 8600명이 남는다.

## 구글 ID 토큰

`gathering.js`, `gathering-join-spike.js`, `gathering-join-stress.js`의 참여 요청은 구글 ID 토큰(`googleIdToken`)이 필요하고, 참여자마다 다른 계정이어야 한다. 진짜 구글 로그인으로는 계정 수십 개의 토큰을 반복해서 만들 수 없어서, 임시 키로 서명한 토큰을 쓰고 앱은 같은 키의 공개 키(JWKS)로 검증한다.

- 앱의 검증 코드는 그대로다. 서명, `iss`, `aud`, `exp`를 운영과 같은 코드가 검사한다. 바뀌는 것은 공개 키를 읽는 주소(`GOOGLE_JWKS_URI`) 하나뿐이다. 운영 코드에 검증을 건너뛰는 경로는 없다.
- `k6/test-jwks.sh`가 임시 RSA 키(`private.pem`)와 JWKS(`public/jwks.json`)를 만든다. `k6/lib/google-id-token.js`가 `private.pem`으로 RS256 서명한 토큰을 만들고, `name`과 `email` 클레임도 담는다. 앱이 둘이 비어 있으면 거절하기 때문이다.
- 확인한 k6 버전은 2.3.0과 2.4.0이다. 스크립트 안에서 `crypto.subtle`로 서명하고 `setup`과 시나리오 함수가 `async`다.
- `GOOGLE_JWKS_URI`는 dev의 부하 테스트에서만 쓴다. prod에는 설정하지 않는다.

로컬 서버로 실행하려면 JWKS를 만들어 서빙하고, 서버가 그 주소를 읽게 한 뒤 스크립트에 키 파일과 `aud`를 넘긴다.

```bash
./k6/test-jwks.sh /tmp/k6-jwks
(cd /tmp/k6-jwks/public && python3 -m http.server 8000 --bind 127.0.0.1) &

set -a; source .env; set +a
GOOGLE_JWKS_URI=http://127.0.0.1:8000/jwks.json ./gradlew bootRun

k6 run -e JWT_SECRET="$JWT_SECRET" -e GOOGLE_CLIENT_ID="$GOOGLE_CLIENT_ID" \
    -e GOOGLE_TEST_KEY_FILE=/tmp/k6-jwks/private.pem k6/gathering.js
```

## dev에서 실행하고 결과 보내기

k6는 앱과 CPU를 나눠 쓰지 않게 별도 VM(`infra/loadgen`)에서 실행한다. 사용자가 없는 시간에 실행하고, 끝나면 VM을 지운다. 사전 준비(Grafana Cloud 스택과 토큰 등록)는 `infra/README.md`의 "지표"를 따른다.

```bash
export PROJECT_ID=<프로젝트 ID>
./infra/scripts/loadgen.sh up                       # k6 VM 생성. 테스트 JWKS 서버와 호스트 지표 수집이 함께 시작된다
./infra/scripts/loadtest-auth.sh on                 # 앱이 테스트 JWKS로 구글 ID 토큰을 검증하도록 블루그린 배포로 바꾼다
./infra/scripts/loadgen.sh run gathering-join-spike.js
./infra/scripts/loadtest-auth.sh off                # 구글 JWKS로 되돌린다
# Cloud SQL 지표는 최대 165초 늦게 보이므로 테스트 뒤 5분 이상 기다린 다음 지운다
./infra/scripts/loadgen.sh down
```

- `loadtest-auth.sh off`를 하지 않으면 dev의 실제 구글 로그인이 실패한다. `loadgen.sh down`은 이 값이 남아 있거나 앱에 접속해 확인하지 못하면 지우지 않고 멈춘다. 앱 VM에 접속할 수 없는 상태라면 `down.sh`로 앱을 먼저 지운다.
- `recommend.js`는 구글 ID 토큰이 필요 없으므로 `loadtest-auth.sh`를 건너뛴다. 대상 주소는 `BASE_URL` 환경변수로 바꾼다(기본값은 `https://mariajou.duckdns.org`).
- 결과는 k6의 `experimental-prometheus-rw` 출력으로 Grafana Cloud에 바로 보낸다. `k6-run`이 `K6_PROMETHEUS_RW_SERVER_URL`, `K6_PROMETHEUS_RW_USERNAME`, `K6_PROMETHEUS_RW_PASSWORD`를 Secret Manager에서 읽어 넘기고, `K6_PROMETHEUS_RW_TREND_STATS`를 `p(95),p(99)`로 지정한다. 실행마다 `testid` 태그(스크립트 이름과 시각)가 붙는다.
- Alloy를 거치는 경로(`prometheus.receive_http`)는 문서로 확인하지 못해 쓰지 않았다. k6 VM의 Alloy는 호스트 CPU, 메모리, swap, 부하만 보낸다.
- k6 지표의 `name` 태그는 요청 경로로 고정한다. 기본값은 URL이라 `recommend.js`처럼 쿼리 문자열이 매번 다르면 요청마다 새 시리즈가 생긴다. 로컬에서 목 서버로 짧게 돌려 보니 고정 전 22,835종이던 `name`이 1종이 됐다. 무료 플랜의 활성 시리즈 한도는 1만 개다.

## dev 기준선

2026-12-08에 이미지 `da8988d`로 처음 측정했다. 앱 VM은 `e2-small`, DB는 `db-f1-micro`(`DB_POOL_SIZE` 8), k6 VM은 `e2-standard-2`다. 이전 측정값이 없으므로 성능 개선의 근거가 아니라 다음 측정의 비교 대상이다. 임계값은 목표값이라 이 결과에 맞춰 완화하지 않았다.

| 스크립트 | 실행 | 처리량(req/s) | p95 | p99 | 오류율 |
|---|---|---|---|---|---|
| `recommend.js` | 1차 | 52.8 | 974ms | 2.2s | 0% |
| `recommend.js` | 2차 | 83.9 | 519ms | 770ms | 0% |
| `recommend.js` | 3차 | 65.2 | 749ms | 1.25s | 0% |
| `gathering.js` 분담금 조회 | 1차 | 139.5(참여 포함) | 264ms | 437ms | 0% |
| `gathering.js` 분담금 조회 | 2차 | 106.1(참여 포함) | 757ms | 1.23s | 0% |
| `gathering-join-spike.js` | 1차 | 79.4 | 4.26s | 5.88s | 0% |

- `gathering.js`의 참여 요청 p95는 1차 370ms, 2차 1.76s였다. 표본은 실행마다 10건이다.
- 같은 스크립트도 실행마다 차이가 크다. 한 번의 결과로 개선 여부를 판단하지 않고 여러 번 실행해 비교한다. 차이의 원인은 확인하지 못했다.
- `recommend.js`는 앱 VM CPU가 85~95%였고 DB 커넥션 8개가 모두 사용 중이었다. 같은 시간대의 Cloud SQL CPU는 약 10%였고 k6 VM CPU는 최대 11%였다. 앱 VM CPU를 병목으로 본다.
- 스파이크는 요청 스레드 200개가 모두 사용 중이었고 커넥션 대기가 약 190건이었다. 앱 VM CPU는 50% 안팎으로 내려갔다. 상한이 찬 모임의 요청도 모임 행을 잠그고 참여자를 읽은 뒤 거절하므로, 요청이 한 줄로 처리되는 것을 원인으로 추정한다.
- 스파이크에서 참여자는 정확히 20명이었고 5xx는 없었다. 참여 성공의 p95는 184ms였다. `dropped_iterations`는 2,930건이라 `count == 0` 기준도 넘었다. 설계한 부하가 다 걸리지 않았으므로 처리량과 응답 시간은 설계한 부하 전체의 결과가 아니다.
- 배포 중 swap 입출력은 두 색상이 겹치는 동안과 Alloy를 다시 만들 때 잠깐 나타났고 계속되지 않았다. 부하 없이 측정했다.

## dev 전후 비교

2026-12-13에 개선 전(`5a5d3bf`)과 개선 후(`751efc8`)를 같은 날 쟀다(이슈 #257). 앱, DB, k6 VM 사양은 기준선과 같고, k6 스크립트는 양쪽 모두 개선 후의 것을 썼다. 시나리오마다 워밍업 1회를 버리고 3회를 재서 중앙값과 범위를 적는다. 전후의 범위가 겹치면 차이를 확인하지 못한 것으로 본다.

| 지표 | 개선 전 | 개선 후 |
|---|---|---|
| 추천 처리량(req/s) | 68.2 (62.9~68.2) | 120.7 (105.0~129.7) |
| 추천 p95 | 707ms (705~718ms) | 478ms (465~497ms) |
| 추천 p99 | 960ms (778~967ms) | 729ms (515~739ms) |
| 참여 스파이크 p95 | 3.45s (3.33~3.59s) | 30ms (26~38ms) |
| 참여 스파이크 p99 | 5.04s (4.79~5.04s) | 50ms (49~105ms) |
| 참여 스파이크 누락 | 2,218건 (2,058~2,369) | 0건 |
| `gathering.js` 참여 p95 | 777ms (679ms~1.23s) | 895ms (648~944ms), 차이를 확인하지 못함 |
| `gathering.js` 분담금 조회 p95 | 481ms (458~496ms) | 463ms (328~500ms), 차이를 확인하지 못함 |

추천 p95는 줄었지만 목표인 300ms에는 미달이다. 오류율은 추천 6회 모두 0%였다.

스트레스는 모든 임계값을 통과한 가장 높은 단계를 적는다. 첫 단계는 양쪽에서 누락이나 p99 때문에 넘긴 실행이 있어 판정에서 뺐다.

| 대상 | 개선 전 | 개선 후 | 실행 |
|---|---|---|---|
| 추천 | 50 req/s | 100 req/s | 각 1회. 개선 전 75 req/s는 응답 시간은 기준 안이었고 23건이 누락됐다 |
| 참여 | 80 req/s | 60 req/s | 각 2회. 개선 후 80 req/s의 p95는 4.81s와 10s였다 |

- 3회씩 잰 위 표의 `gathering.js` 두 지표로는 전후를 가를 수 없었다. 분담금 조회 VU 20개가 쉬지 않고 요청해 앱이 포화 상태였고(CPU 최대 99%, DB 커넥션 8개 사용에 12~13건 대기), 응답 시간 대부분이 대기 시간이었다. 참여 요청은 실행당 10건이라 p95가 가장 느린 요청에 좌우됐다. 처리량도 같은 코드에서 131~204 req/s로 벌어졌고 그 원인은 확인하지 못했다.
- `gathering.js`를 변경 전과 후로 번갈아 10회씩 다시 잰 결과, 분담금 조회의 응답 시간은 전후 차이를 확인하지 못했다(p95 중앙값 502ms와 500ms). 참여 응답 시간의 중앙값은 345ms와 527ms로 변경 후가 높았지만, 실행별 범위(184~437ms, 133~736ms)가 겹쳐 차이를 확인하지 못한 것으로 본다. 차이가 있다면 상한이 남은 모임의 참여가 DB 커넥션을 두 번 빌리는 것이 원인으로 추정된다. 고정 요청률로 다시 잰 결과는 아래 "`gathering.js` 고정 요청률 기준선"에 있다.
- 개선 전 스파이크는 요청 스레드 200개가 모두 사용 중이고 DB 커넥션 대기가 최대 192건인데 앱 VM CPU는 평균 19%였다. 모임 행 잠금을 차례로 기다린 것이 원인이다. 개선 후에는 커넥션 대기가 없었다.
- 참여 스트레스의 한계는 낮아졌다. 80 req/s 단계에서 요청 스레드가 모두 차고 커넥션 대기가 생겼지만 CPU와 GC는 낮았고, 원인은 확인하지 못했다.
- 중간 코드(`177b672`)는 추천 p95가 979ms로 개선 전보다 나빴다. Redis 명령이 300ms를 넘겨 실패한 조회가 31,272건 중 2,203건이었다. 카탈로그 버전만 읽게 바꾼 뒤의 값이 위의 개선 후 값이다.
- 참여 스트레스는 실행할 때마다 참여자가 DB에 쌓인다. 개선 전 코드를 데이터가 쌓인 뒤 다시 재도 80 req/s를 통과했다.
- `redis_errors_total`과 `app-blue`, `app-green`의 로그가 Grafana Cloud에 들어오는 것을 확인했다. 부하 테스트 3시간의 로그는 약 23MB였다. 무료 플랜은 로그 50GB와 보존 14일이다.

## `gathering.js` 고정 요청률 기준선

2026-12-13에 참여 초당 5건, 분담금 조회 초당 50건으로 쟀다(이슈 #263). 앱, DB, k6 VM 사양은 위와 같고, k6 스크립트는 양쪽 모두 같은 것을 썼다. 참여 사전 검사를 넣기 전(`5a5d3bf`)과 넣은 뒤(`751efc8`)를 번갈아 배포했고, 배포할 때마다 워밍업 1회를 버리고 3회씩, 한쪽에 6회를 쟀다. 두 커밋 사이에서 참여와 분담금 조회 경로의 변경은 사전 검사뿐이다. 값은 실행별 값의 중앙값과 범위다.

| 지표 | 변경 전 | 변경 후(기준선) |
|---|---|---|
| 참여 응답 시간 중앙값 | 30.6ms (29.7~32.8ms) | 35.0ms (34.8~36.0ms) |
| 참여 p95 | 33.9ms (33.0~36.6ms) | 38.7ms (37.4~39.9ms) |
| 분담금 조회 p95 | 27.4ms (26.9~29.0ms) | 27.6ms (27.1~27.8ms), 차이를 확인하지 못함 |
| 분담금 조회 p99 | 30.8ms (29.0~34.0ms) | 31.6ms (30.6~32.7ms), 차이를 확인하지 못함 |

- 참여는 사전 검사 뒤에 중앙값과 p95가 약 5ms 길어졌다. 두 구간 모두 같은 방향이었고 범위가 겹치지 않는다.
- 전후 비교 전에 `751efc8`에서 워밍업 뒤 5회를 연속으로 재니 참여 중앙값은 33.4~35.7ms, 참여 p95는 36.8~40.2ms, 분담금 조회 p95는 26.1~28.4ms였다. 이 5회를 변경 후에 더해도 참여의 범위는 변경 전과 겹치지 않지만, p95의 간격은 0.2ms다.
- 모든 실행이 임계값을 통과했고 실패와 누락은 없었다. 임계값은 위 "모임 참여와 분담금 조회"의 목표값 그대로다.

## 로컬 프로파일링 (추천)

2026-12-11에 `recommend.js`를 로컬에서 돌려 병목을 찾았다(이슈 #257). k6와 앱이 같은 Mac에서 실행됐고, 워밍업 1회 뒤 JFR과 지표 수집을 켠 채 1회씩 쟀다. 병목을 찾는 값이라 개선 효과의 근거나 한계 값으로 쓰지 않는다.

| 지표 | 변경 전 | 역직렬화 재사용, 추천 트랜잭션 제거 | 카탈로그 조회 서비스 분리 |
|---|---|---|---|
| 처리량 | 253 req/s | 294 req/s | 295 req/s |
| p95 | 103ms | 92ms | 90ms |
| 요청당 DB 커넥션 점유 | 34ms | 28ms(14ms씩 2번) | 4.8ms |
| 요청당 커넥션 대기 | 23ms | 18ms | 0.1ms 미만 |
| 커넥션 풀(10개) 상태 | 가득 차고 약 10건 대기 | 가득 차고 대기 | 1~2개 사용, 대기 없음 |
| CPU 표본 중 캐시 역직렬화 | 32% | 0.5% 미만 | 0.5% 미만 |

- 마지막 측정의 CPU 표본은 점수 계산 73%, 프레임워크 18%, Redis 읽기 4%였다. 변경 전의 점수 계산은 48%였다.
- 이전 이슈의 로컬 측정값은 `docs/decisions/pairing.md`의 #107, #184 결정 등 이슈별 결정 기록에 있다.

## 지표 이상 판단 기준

서버가 무너졌을 때 원인이 앱, DB, Redis, 부하 생성기 중 어디인지 같은 시간축에서 가른다. 아래 값은 현재 설정에서 계산한 기준이고, GCP에서 측정한 뒤 재조정한다.

| 지표 | 이상으로 보는 값 | 가리키는 곳 |
|---|---|---|
| k6 VM의 CPU | 80% 초과가 계속된다 | 부하 생성기가 한계다. 이 구간의 k6 응답 시간은 신뢰하지 않는다 |
| k6 `dropped_iterations` | 0이 아니다 | k6 VU가 모자란다. 응답이 느려 VU가 `maxVUs`까지 늘어난 것일 수 있으므로 응답 시간과 k6 VM의 CPU를 함께 본다 |
| `hikaricp_connections_pending` | 0보다 큰 상태가 10초 이상 간다 | 커넥션 풀 고갈이다. `active`가 `max`(`DB_POOL_SIZE` 기본 8)에 붙어 있는지 함께 본다 |
| `tomcat_threads_busy_threads` | `config_max_threads`(기본 200)의 90% 이상 | 요청 스레드 포화다 |
| 앱 VM의 CPU | 80% 초과가 계속된다 | 앱 CPU가 한계다 |
| swap(`node_vmstat_pswpin`, `pswpout`) | 계속 0이 아니다 | 앱 VM의 메모리 부족이다. `infra.md`의 e2-medium 전환 조건이다 |
| `jvm_gc_pause_seconds_sum`의 1분 증가율 | 0.1초/초 초과 | GC가 시간의 10% 이상을 쓴다. 힙(`-Xmx384m`)을 본다 |
| `redis_memory_used_bytes` | `maxmemory`(128MiB)의 80% 이상 | 가득 차면 `noeviction`이라 리프레시 토큰 저장이 실패한다 |
| `symphonia_catalog_cache_lookups_total{result="error"}` | 0보다 크다 | Redis를 읽지 못해 DB로 간다. `miss`는 24시간 만료 뒤 첫 요청에만 정상이다 |
| Cloud SQL 연결 수 | 20 초과 | `db-f1-micro`의 상한은 25다. 앱 두 색상이 겹치는 배포 중에는 두 배로 계산한다 |
| Cloud SQL CPU | 80% 초과가 계속된다 | DB가 병목이다 |

서버 p99와 k6 p99의 차이로는 병목 위치를 판단하지 않는다. k6 분위수는 요청 이름, 상태, 시나리오별로 실행 시작부터 누적한 값이고, 서버 패널은 최근 1분의 전체 요청을 합산한 값이라 요청 집합과 관측 구간이 다르다. 지연이 회복된 뒤에도 k6의 p99는 높게 남을 수 있다.

대시보드 JSON은 `infra/grafana/dashboard.json`에 있고 Grafana의 Import로 가져온다. Cloud SQL 패널의 지표 이름은 dev의 Alloy exporter가 내보내는 이름과 같다.
