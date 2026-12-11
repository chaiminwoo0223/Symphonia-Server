# dev 인프라

`mariajou.duckdns.org`로 서비스하는 dev 환경의 Terraform 코드와 운영 스크립트다. prod에는 적용하지 않는다.

## 구성

| 모듈 | 리소스 | 수명 |
|---|---|---|
| `persistent` | API, VPC, IAP SSH 방화벽, 고정 IP, Cloud SQL, Artifact Registry, Secret Manager, 배포용 Workload Identity와 서비스 계정 | `teardown.sh`로 삭제 |
| `app` | 서비스 계정, 80·443 방화벽, 앱 VM(e2-small, swap 4GB), 배포 서비스 계정의 VM 접속 권한 | `down.sh`로 삭제 |
| `loadgen` | k6 VM | 테스트할 때만 생성 |

앱 VM은 `deploy/dev/compose.yaml`로 앱(`app-blue`, `app-green`), Redis, Caddy를 실행한다.

## 사전 준비

1. dev 전용 GCP 프로젝트를 만들고 결제를 연결한다.
2. Terraform 1.11 이상, gcloud, Docker, jq를 설치한다.
3. `gcloud auth login`과 `gcloud auth application-default login`을 실행한다.
4. 카카오 앱 ID, 구글 웹 클라이언트 ID, NAVER API HUB 키, FCM 서비스 계정 키 JSON 파일을 준비한다.
5. `export PROJECT_ID=<프로젝트 ID>`를 실행한다. 모든 스크립트가 이 값을 요구한다.

## 처음 배포

```bash
./infra/scripts/up.sh              # 계획을 확인하고 yes를 입력한다
# DuckDNS의 IP를 출력된 고정 IP로 바꾼다
./infra/scripts/deploy.sh          # 커밋한 상태에서 실행한다
./infra/scripts/import-catalog.sh
./infra/scripts/sync-github.sh     # GitHub Actions 배포를 쓸 때. gh에 저장소 admin 계정으로 로그인해야 한다
```

- `up.sh`는 값이 없는 비밀값만 등록한다. 외부에서 발급받은 값 10개는 입력을 요청한다. 10개는 카카오 앱 ID, 구글 웹 클라이언트 ID, NAVER API HUB 키 2개, FCM 키, Grafana Cloud 연결 값 5개다. FCM 키는 값 대신 JSON 파일의 경로를 입력한다.
- 반복해서 다시 만들며 검증할 때는 `ACME_CA=https://acme-staging-v02.api.letsencrypt.org/directory`를 붙여 `deploy.sh`를 실행한다. 같은 도메인의 인증서는 발급 횟수에 제한이 있다.

## 배포

`develop`에 머지하면 GitHub Actions의 CI/CD 실행에서 `check`가 성공한 뒤 `deploy` job(`ci-cd.yml`)이 이미지를 빌드해 배포한다. 배포 단계는 로컬 `deploy.sh`와 같은 `build-push.sh`, `release.sh`, VM의 `remote.sh`를 쓴다.

- 블루그린이다. 유휴 색상(`app-blue` 또는 `app-green`)에 새 버전을 띄워 `/actuator/health`가 통과하면 Caddy를 reload해 요청을 넘기고, 이전 색상은 진행 중인 요청이 끝나기를 기다렸다가 종료한다. 헬스 확인에 실패하면 전환하지 않고 이전 버전이 계속 요청을 받는다. 전환한 뒤에도 새 색상을 30초 동안 확인하고, 실패하면 이전 색상으로 되돌린 뒤 새 색상을 내린다.
- 환경을 새로 올렸거나 DB를 다시 만들었다면 첫 배포는 로컬 `deploy.sh`로 한다. DB 접속 값은 로컬 `deploy.sh`만 VM에 전달하고, Actions는 VM에 있는 값을 쓴다.
- `teardown.sh`로 지운 환경을 `up.sh`로 새로 만들면 Workload Identity 풀 이름이 바뀐다. 그때마다 `sync-github.sh`를 실행해 GitHub `dev` environment의 변수(`GCP_PROJECT_ID`, `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_SERVICE_ACCOUNT`)를 맞춘다.
- `sync-github.sh`는 `dev` environment를 요청 본문 그대로 덮어쓴다. 필수 리뷰어 같은 보호 규칙을 따로 설정했다면 실행할 때마다 초기화된다. 이 저장소는 보호 규칙 없이 `develop` 브랜치 제한만 쓴다.
- 변수를 맞추기 전에 `develop`에 머지하면 첫 배포가 인증 단계에서 실패한다. `sync-github.sh`를 먼저 실행한다.
- 배포는 SSH가 끊기거나 Actions가 취소돼도 VM에서 끝까지 실행된다. 진행 상황은 VM의 `/var/log/mariajou-deploy.log`에서 확인한다. 이 파일은 가장 최근 배포의 출력만 담는다.
- 활성 색상 확인: `gcloud compute ssh`로 접속해 `cat /opt/mariajou/caddy/active-upstream.caddy`를 실행한다. 배포가 전환하는 도중에는 파일이 새 색상을 보여 주어도 Caddy가 아직 이전 색상으로 요청을 보낼 수 있으므로, 배포가 끝난 뒤 확인한다.
- 이전 버전으로 되돌리기: GitHub Actions의 CI/CD에서 Run workflow를 눌러 `develop` 브랜치를 선택하고 되돌릴 이미지 태그(커밋 SHA 앞 7자리)를 입력한다. 태그는 `gcloud artifacts docker tags list <저장소 주소> --project "$PROJECT_ID"`로 확인한다. Registry는 최근 5개와 하루 안의 이미지만 남긴다. 되돌리기도 일반 배포와 같은 `concurrency` 그룹이라 대기 중에 다른 배포가 들어오면 취소된다. 요청하기 전에 `develop`의 CI/CD 실행이 모두 끝났는지 확인한다. 되돌린 뒤 `develop`에 다음 커밋이 들어가면 그 커밋이 다시 배포되므로, 문제의 커밋은 `develop`에서도 되돌린다.
- 배포 중에는 두 버전이 같은 DB를 쓴다. 마이그레이션은 `architecture` 스킬의 `migration-compat.md`에 있는 호환 규칙을 따른다. 컬럼을 삭제한 배포 뒤에는 그 컬럼을 쓰는 버전으로 되돌릴 수 없고, 새 enum 값을 저장한 뒤에는 그 값을 읽지 못하는 버전으로 되돌릴 수 없다. 되돌리기는 이미지 태그만 확인하므로 되돌리기 전에 직접 확인한다. 앱이 둘 떠 있는 동안 DB 연결도 두 배이므로 `DB_POOL_SIZE`를 올릴 때는 두 배로 계산한다.
- 두 색상이 겹치는 동안 JVM이 2개 실행된다. 배포 중 VM에서 swap 입출력이 계속되면 `machine_type`을 `e2-medium`으로 올린다.

## 지표와 로그

앱 VM의 `alloy` 컨테이너가 앱(두 색상), 호스트, Redis, Cloud SQL의 지표와 앱 로그를 Grafana Cloud로 보낸다. 설정은 `deploy/dev/alloy/config.alloy`에 있다.

- Grafana Cloud 스택을 만들고 메트릭 쓰기(`metrics:write`)와 로그 쓰기(`logs:write`) 권한이 있는 API 토큰을 발급해 `GRAFANA_CLOUD_API_TOKEN`으로 등록한다. `GRAFANA_CLOUD_METRICS_URL`, `GRAFANA_CLOUD_METRICS_USERNAME`은 스택의 Prometheus 연결 정보에 있고, `GRAFANA_CLOUD_LOGS_URL`, `GRAFANA_CLOUD_LOGS_USERNAME`은 Loki 연결 정보에 있다. 로그 주소는 `/loki/api/v1/push`까지 적는다. 사용자 ID는 메트릭과 로그가 서로 다르다.
- 이미 등록한 토큰에 로그 쓰기 권한이 없다면 Grafana Cloud에서 그 토큰에 `logs:write`를 추가한다. `up.sh`는 값이 있는 비밀값을 바꾸지 않는다.
- 이미 만든 환경에서 처음 켜려면 `up.sh`를 다시 실행해 secret을 만들고 값을 입력한 뒤 `deploy.sh`를 실행한다. 값이 없으면 `write_env`가 중단되므로 GitHub Actions 배포도 그 전에는 실패한다.
- 유휴 색상은 내려가 있으므로 그 색상의 `up`이 0인 것은 정상이다.
- 앱은 색상마다 다른 볼륨의 `/app/logs/app.log`에 JSON 로그를 쓰고, `alloy`가 그 파일을 읽는다. 감사 로그의 클라이언트 IP는 가려서 보내므로 원본은 VM에서 확인한다. 표준 출력에만 남는 JVM 종료 메시지(OOM 등)는 `docker compose logs`로 확인한다.
- 수집이 실패해도 배포는 성공하고 경고만 남는다. VM의 `/opt/mariajou`에서 `sudo docker compose --env-file dev.env logs alloy`로 원인을 확인한다.
- `config.alloy`를 바꾸면 `docker run --rm -v "$PWD/deploy/dev/alloy:/cfg:ro" grafana/alloy:v1.22.0 validate /cfg/config.alloy`로 확인한다.

## 내리기

dev 데이터는 보존하지 않는다. 쓰지 않을 때는 전부 삭제한다.

```bash
./infra/scripts/teardown.sh        # 프로젝트 ID를 입력해 확인한다
```

`teardown.sh`는 `loadgen`, `app`, `persistent`를 차례로 삭제하고 상태 버킷을 지운 뒤, `check-leftovers.sh`로 남은 리소스를 확인한다. 상태 버킷을 지우기 전에 실패하면 원인을 고친 뒤 `teardown.sh`를 다시 실행한다. 상태 버킷을 지운 뒤 `check-leftovers.sh`가 실패하면 `teardown.sh`는 상태 버킷이 없어 바로 중단되므로, 남은 리소스를 수동으로 지운 다음 `./infra/scripts/check-leftovers.sh`를 직접 실행한다. 삭제 후에는 DuckDNS 레코드를 지우거나 바꾼다. GCP 감사 로그, 결제 내역, 인증서 투명성 로그는 바로 지울 수 없다. Compute API를 켜면 GCP가 만드는 `default` VPC와 기본 방화벽은 남지만 과금되지 않는다.

`down.sh`는 `teardown.sh`가 VM을 지울 때 쓴다. 단독으로 실행하면 DB와 고정 IP의 요금이 계속 발생한다.

다시 올릴 때는 "처음 배포" 절차를 그대로 따른다. IP가 새로 발급되고 DB 데이터와 내부 비밀값이 새로 만들어진다.

## 그 밖의 작업

- 부하 생성기: `loadgen.sh up`, `run`, `down`과 `loadtest-auth.sh on|off`를 쓴다. 순서와 구글 ID 토큰, 결과 전송은 `k6/README.md`의 "dev에서 실행하고 결과 보내기"를 따른다. dev는 웹이 함께 쓰므로 사용자가 없는 시간에 테스트한다. 테스트가 끝나면 `loadtest-auth.sh off`를 먼저 실행한다.
- VM 접속: `gcloud compute ssh mariajou-dev-app --tunnel-through-iap --zone asia-northeast3-a --project "$PROJECT_ID"`
- 사양 변경: `app`의 `machine_type`, `persistent`의 `db_tier`를 `TF_VAR_machine_type`, `TF_VAR_db_tier`로 바꾼다. DB 사양을 바꾸면 `DB_POOL_SIZE=<크기>`를 붙여 `deploy.sh`를 실행해 연결 풀 크기를 함께 조정한다. 지정하지 않으면 8이다.
