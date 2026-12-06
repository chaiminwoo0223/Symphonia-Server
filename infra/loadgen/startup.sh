#!/usr/bin/env bash
# VM이 부팅할 때마다 실행되므로, 여러 번 실행해도 같은 결과가 되게 작성한다.
# k6, Grafana Alloy(호스트 지표), 테스트용 구글 JWKS 서버를 준비한다.
set -euo pipefail

export DEBIAN_FRONTEND=noninteractive

metadata() { curl -fsS -H 'Metadata-Flavor: Google' "http://metadata.google.internal/computeMetadata/v1/$1"; }

# 비밀값은 VM의 서비스 계정으로 직접 읽는다. 명령 인자에 남기지 않는다.
secret() {
    local project token
    project="$(metadata project/project-id)"
    token="$(metadata instance/service-accounts/default/token | jq -r .access_token)"
    printf 'header = "Authorization: Bearer %s"\n' "$token" |
        curl -fsS --config - \
            "https://secretmanager.googleapis.com/v1/projects/${project}/secrets/$1/versions/latest:access" |
        jq -r .payload.data | base64 -d
}

if ! command -v jq > /dev/null || ! command -v xxd > /dev/null; then
    apt-get update
    apt-get install -y ca-certificates curl gnupg jq openssl python3 xxd
fi

if ! command -v k6 > /dev/null; then
    curl -fsSL https://dl.k6.io/key.gpg | gpg --dearmor --yes -o /usr/share/keyrings/k6-archive-keyring.gpg
    echo 'deb [signed-by=/usr/share/keyrings/k6-archive-keyring.gpg] https://dl.k6.io/deb stable main' > /etc/apt/sources.list.d/k6.list
    apt-get update
    apt-get install -y k6
fi

if ! command -v alloy > /dev/null; then
    install -d -m 755 /etc/apt/keyrings
    curl -fsSL https://apt.grafana.com/gpg.key | gpg --dearmor --yes -o /etc/apt/keyrings/grafana.gpg
    echo 'deb [signed-by=/etc/apt/keyrings/grafana.gpg] https://apt.grafana.com stable main' > /etc/apt/sources.list.d/grafana.list
    apt-get update
    apt-get install -y alloy
fi

# 메타데이터로 받은 파일을 설치한다.
metadata instance/attributes/k6-run > /usr/local/bin/k6-run
metadata instance/attributes/test-jwks > /usr/local/bin/test-jwks.sh
chmod 755 /usr/local/bin/k6-run /usr/local/bin/test-jwks.sh

# 테스트용 키와 JWKS는 VM이 처음 부팅할 때 한 번만 만든다. VM과 함께 사라지므로 이 키로는 테스트가 끝난 dev에서 토큰을 만들 수 없다.
/usr/local/bin/test-jwks.sh /opt/loadtest

cat > /etc/systemd/system/loadtest-jwks.service <<'UNIT'
[Unit]
Description=부하 테스트용 구글 JWKS
After=network.target

[Service]
ExecStart=/usr/bin/python3 -m http.server 8000 --bind 0.0.0.0 --directory /opt/loadtest/public
DynamicUser=yes
Restart=always

[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
systemctl enable loadtest-jwks
systemctl restart loadtest-jwks

metadata instance/attributes/alloy-config > /etc/alloy/config.alloy
chmod 644 /etc/alloy/config.alloy
(
    umask 077
    cat > /etc/default/alloy <<ENV
CONFIG_FILE="/etc/alloy/config.alloy"
CUSTOM_ARGS="--disable-reporting"
RESTART_ON_UPGRADE=true
GRAFANA_CLOUD_METRICS_URL="$(secret GRAFANA_CLOUD_METRICS_URL)"
GRAFANA_CLOUD_METRICS_USERNAME="$(secret GRAFANA_CLOUD_METRICS_USERNAME)"
GRAFANA_CLOUD_API_TOKEN="$(secret GRAFANA_CLOUD_API_TOKEN)"
ENV
)
systemctl enable alloy
systemctl restart alloy
