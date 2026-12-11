# dev 인프라

`architecture` 스킬의 하위 문서다. 언제 읽는지는 `SKILL.md`의 하위 문서 표를 참고한다. 근거는 `docs/decisions/infra.md`에 있다.

- Terraform은 dev 환경만 다룬다. 전용 GCP 프로젝트를 사용하고, 실행 순서는 `infra/README.md`를 따른다.
- 모듈은 `persistent`, `app`, `loadgen`으로 나눈다. VM과 함께 지워도 되는 리소스만 `app`에 둔다.
- dev 데이터는 보존하지 않는다. 쓰지 않을 때는 `teardown.sh`로 전부 삭제한다.
- DB 자동 백업, 디스크 자동 확장, DB 덤프는 쓰지 않는다.
- 앱, Redis, Caddy는 앱 VM의 Docker Compose로 실행하고, DB만 Cloud SQL로 분리한다.
- 외부에는 80, 443 포트만 연다. SSH는 IAP 대역만 허용한다.
- DB는 공인 IP를 쓰되 앱 VM의 고정 IP만 허용하고 `verify-ca`로 접속한다. 사설 IP 피어링은 만들지 않는다.
- 비밀값의 이름은 `infra/secrets.txt`에만 적는다. 값은 Secret Manager에 Terraform 밖에서 등록하고, 상태에 남기지 않는다. DB 비밀번호만 `password_wo`로 전달해 상태에 남기지 않는다.
- `GATHERING_MASTER_KEY`는 DB에 데이터가 있는 동안 바꾸지 않는다.
- Redis는 swap을 쓰지 않게 하고 `noeviction`과 AOF를 유지한다. 앱에는 `MALLOC_ARENA_MAX=2`를 유지한다.
- 새 리소스는 `teardown.sh`로 삭제되게 하고, `check-leftovers.sh`에 확인 항목을 추가한다.
- 부하 테스트는 `loadgen` VM에서 사용자가 없는 시간에 실행하고, 끝나면 VM을 지운다.

## 배포

- dev 앱은 GitHub Actions(`ci-cd.yml`)의 `deploy` job이 블루그린으로 배포한다. `develop` push의 `check`가 성공한 뒤와 `develop`에서 수동으로 되돌릴 때만 실행한다.
- `concurrency`는 워크플로가 아니라 job에 둔다. 배포 job은 `deploy-dev` 그룹에 `cancel-in-progress: false`를 지정한다. 진행 중인 배포를 취소하지 않는다. 대기 중인 실행은 최신 하나만 남는다.
- `check`가 성공해도 그 커밋이 `develop`의 최신 커밋이 아니면 배포하지 않는다. 이전 커밋의 CI를 다시 실행해도 이전 버전이 배포되지 않는다.
- 앱 VM은 `app-blue`, `app-green`을 두고 요청은 활성 색상으로만 보낸다. 활성 색상은 `caddy/active-upstream.caddy`가 정한다. 배포는 유휴 색상을 띄워 `/actuator/health`가 통과한 뒤 Caddy를 reload해 전환한다. 헬스 확인이나 전환에 실패하면 이전 색상을 유지한다. Caddy가 다시 만들어진 뒤 reload가 실패하면 실행 중인 Caddy가 유휴 색상을 가리킬 수 있으므로, 파일을 되돌린 뒤 다시 reload해 확인하고 확인하지 못하면 유휴 색상을 내리지 않는다. 전환한 뒤에도 새 색상의 헬스를 30초 동안 다시 확인하고, 실패하면 이전 색상으로 되돌린 뒤 새 색상을 내린다. 이전 색상은 이 확인을 통과한 뒤에 종료한다.
- 배포 단계의 실행은 `deploy/dev/remote.sh`가 맡는다. 로컬 `deploy.sh`와 Actions는 같은 `build-push.sh`와 `release.sh`를 쓴다. VM에 DB 접속 값을 전달하는 것은 로컬 `deploy.sh`뿐이고, Actions는 이전 값을 그대로 쓴다. VM에서는 `flock`으로 배포를 하나만 실행한다. 업로드는 잠금보다 먼저 실행되므로 실행마다 `/tmp/mariajou-upload-*` 디렉터리를 따로 만들고, 그 경로를 `UPLOAD_DIR`로 `remote.sh`에 넘기며 끝나면 지운다. `remote.sh`는 HUP과 PIPE를 무시해 SSH가 끊겨도 끝까지 실행하고, 출력을 `/var/log/mariajou-deploy.log`에 남긴다. 시작할 때 `active-upstream.caddy`를 기준으로 Caddy를 reload해 이전 배포가 남긴 어긋남을 맞추고, 새 Caddyfile은 전환 직전에 반영한다.
- 새 환경의 첫 배포와 DB 접속 값 변경은 로컬 `deploy.sh`로 한다. `up.sh` 뒤에는 `sync-github.sh`로 GitHub `dev` environment의 변수를 맞춘다.
- GCP 인증은 Workload Identity Federation만 쓰고 서비스 계정 키를 만들지 않는다. attribute condition은 이 저장소와 `develop` 브랜치로 제한한다.
- 이전 버전으로 되돌릴 때는 `ci-cd.yml`의 `workflow_dispatch`에 이미지 태그(커밋 SHA)를 넣는다. 되돌리기도 같은 `concurrency` 그룹이라 대기 중에 다른 배포가 들어오면 취소되므로, 요청하기 전에 `develop`의 CI/CD 실행이 모두 끝났는지 확인한다. 마이그레이션 호환은 `migration-compat.md`를 따른다.
- 두 색상이 겹치는 동안 JVM이 2개이므로 색상마다 `mem_limit`과 `stop_grace_period: 40s`를 둔다. `stop_grace_period`는 앱의 종료 대기(30초)보다 길어야 요청이 끊기지 않는다.
- 컨테이너 로그는 `json-file`의 `max-size`와 `max-file`로 제한한다. 이미지는 배포가 끝날 때 쓰지 않는 것을 지운다.
- 지표와 로그 수집을 추가할 때는 두 색상 컨테이너를 모두 대상으로 한다.

## 지표

- 지표는 앱 VM의 Compose에서 실행하는 Grafana Alloy(`alloy`)가 수집해 Grafana Cloud로 보낸다. 설정은 `deploy/dev/alloy/config.alloy`가 단일 소스이고, 바꾸면 `alloy validate`와 `alloy fmt`로 확인한다.
- 앱은 `app-blue:8081`과 `app-green:8081`을 컨테이너 네트워크 안에서 수집한다. 유휴 색상은 내려가 있어 `up`이 0이므로 이 값만으로 장애로 보지 않는다.
- 호스트 지표는 `prometheus.exporter.unix`의 collector를 `cpu`, `meminfo`, `vmstat`, `loadavg`로 제한한다. 기본값은 호스트당 1천 개가 넘는 시리즈를 만들어 무료 한도(활성 시리즈 1만 개)를 쓴다. collector를 늘리면 활성 시리즈 수를 다시 확인한다.
- 모든 지표에는 `environment` 라벨 하나만 붙인다. 요청 id, 회원 id, IP처럼 값이 늘어나는 항목은 라벨로 쓰지 않는다.
- Grafana 연결 값(`GRAFANA_CLOUD_METRICS_URL`, `GRAFANA_CLOUD_METRICS_USERNAME`, `GRAFANA_CLOUD_LOGS_URL`, `GRAFANA_CLOUD_LOGS_USERNAME`, `GRAFANA_CLOUD_API_TOKEN`)은 `infra/secrets.txt`에 이름만 적고 값은 Secret Manager에 둔다.
- 앱 VM의 서비스 계정에는 `roles/monitoring.viewer`만 더해 Cloud SQL 지표를 읽는다. 지표 수집이 실패해도 배포를 막지 않고 경고만 남긴다.

## 로그

- 앱 로그는 색상마다 다른 볼륨의 `/app/logs/app.log`에 쓰고 Alloy가 읽는다. Docker 소켓과 호스트의 로그 디렉터리는 마운트하지 않는다.
- 로그 라벨은 `environment`, `job`, `color`만 붙인다.
- 감사 로그의 클라이언트 IP는 Alloy가 가려서 보낸다. 감사 로그 형식을 바꾸면 `config.alloy`의 `stage.replace`를 함께 확인한다.
- dev와 prod는 ECS 형식의 JSON 로그를, local은 텍스트 로그를 남긴다.

## 부하 테스트 연동

- k6 VM(`loadgen`)은 전용 서비스 계정으로 `JWT_SECRET`, `GOOGLE_CLIENT_ID`, Grafana 연결 값 3개만 읽는다. `k6-run`이 VM에서 직접 읽어 환경변수로만 넘기고 명령 인자에 남기지 않는다.
- 참여 요청의 구글 ID 토큰은 k6 VM이 부팅할 때 만든 임시 RSA 키로 서명한다. 앱은 `GOOGLE_JWKS_URI`가 가리키는 k6 VM의 JWKS로 검증하고, 검증 코드는 바꾸지 않는다. 키는 VM과 함께 사라진다.
- `GOOGLE_JWKS_URI`는 `loadtest-auth.sh on|off`로만 바꾸고, prod에는 설정하지 않는다. 테스트가 끝나면 `off`를 실행한다. `loadgen.sh down`은 값이 남아 있거나, 앱 VM이 있는데 확인하지 못하면 멈춘다. `loadtest-auth.sh`의 재배포는 VM의 배포 잠금 안에서 현재 이미지가 그대로인지 확인한 뒤에만 `GOOGLE_JWKS_URI`를 바꾸고, 이미지가 바뀌었으면 중단한다. `on`이 전환에 실패하면 값을 지운다.
- JWKS 포트(8000)는 앱 VM(`web` 태그)에서 오는 요청만 받는다.
- k6 결과는 Grafana Cloud로 직접 보낸다. URL의 값이 달라지는 k6 요청은 `name` 태그를 경로로 고정한다.
