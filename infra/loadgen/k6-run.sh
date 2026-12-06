#!/usr/bin/env bash
# k6 VM에서 k6 스크립트를 실행하고 결과를 Grafana Cloud로 보낸다. loadgen.sh run이 호출한다.
# 사용법: k6-run <스크립트 경로> [k6 인자...]
# 비밀값은 VM의 서비스 계정으로 직접 읽어 환경변수로만 넘긴다. 명령 인자와 셸 기록에 남기지 않는다.
set -euo pipefail

script="${1:?사용법: k6-run <스크립트 경로> [k6 인자...]}"
shift

metadata() { curl -fsS -H 'Metadata-Flavor: Google' "http://metadata.google.internal/computeMetadata/v1/$1"; }

project="$(metadata project/project-id)"
token="$(metadata instance/service-accounts/default/token | jq -r .access_token)"

secret() {
    printf 'header = "Authorization: Bearer %s"\n' "$token" |
        curl -fsS --config - \
            "https://secretmanager.googleapis.com/v1/projects/${project}/secrets/$1/versions/latest:access" |
        jq -r .payload.data | base64 -d
}

JWT_SECRET="$(secret JWT_SECRET)"
GOOGLE_CLIENT_ID="$(secret GOOGLE_CLIENT_ID)"
K6_PROMETHEUS_RW_SERVER_URL="$(secret GRAFANA_CLOUD_METRICS_URL)"
K6_PROMETHEUS_RW_USERNAME="$(secret GRAFANA_CLOUD_METRICS_USERNAME)"
K6_PROMETHEUS_RW_PASSWORD="$(secret GRAFANA_CLOUD_API_TOKEN)"
export JWT_SECRET GOOGLE_CLIENT_ID K6_PROMETHEUS_RW_SERVER_URL K6_PROMETHEUS_RW_USERNAME K6_PROMETHEUS_RW_PASSWORD
export GOOGLE_TEST_KEY_FILE=/opt/loadtest/private.pem
# 서버 지표와 k6 결과를 같은 시간축에서 비교하려면 p95와 p99가 필요하다. 기본값은 p(99)뿐이다.
export K6_PROMETHEUS_RW_TREND_STATS='p(95),p(99)'

# 실행마다 다른 testid를 붙여 Grafana에서 실행을 구분한다. 시리즈는 실행마다 늘지만, 활성 시리즈는 최근에 받은 시리즈만 센다.
exec k6 run --out experimental-prometheus-rw --tag "testid=$(basename "$script" .js)-$(date +%Y%m%d-%H%M%S)" "$script" "$@"
