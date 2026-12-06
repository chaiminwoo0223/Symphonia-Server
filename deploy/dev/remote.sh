#!/usr/bin/env bash
# VM에서 root로 실행한다. infra/scripts가 올린 뒤 호출하므로 직접 실행하지 않는다.
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/mariajou}"
UPLOAD_DIR="${UPLOAD_DIR:-/tmp/mariajou-upload}"
ENV_FILE="${APP_DIR}/dev.env"
# 로컬 deploy.sh만 쓰는 DB 접속 값이다. GitHub Actions의 배포는 이 값을 다시 받지 않고 그대로 쓴다.
SETTINGS_FILE="${APP_DIR}/settings.env"
# 활성 색상의 reverse_proxy 한 줄이다. Caddy가 이 파일로 요청을 보낼 색상을 정한다.
UPSTREAM_FILE="${APP_DIR}/caddy/active-upstream.caddy"
HEALTH_ATTEMPTS="${HEALTH_ATTEMPTS:-60}"
HEALTH_INTERVAL="${HEALTH_INTERVAL:-3}"

die() { printf '✗ %s\n' "$*" >&2; exit 1; }
compose() { docker compose --env-file "$ENV_FILE" -f "${APP_DIR}/compose.yaml" "$@"; }

metadata_token() {
    curl -fsS -H 'Metadata-Flavor: Google' \
        http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token |
        jq -r .access_token
}

# 비밀값은 VM의 서비스 계정으로 직접 읽는다. 로컬 머신과 명령 인자를 거치지 않는다.
secret() {
    printf 'header = "Authorization: Bearer %s"\n' "$2" |
        curl -fsS --config - \
            "https://secretmanager.googleapis.com/v1/projects/$1/secrets/$3/versions/latest:access" |
        jq -r .payload.data | base64 -d
}

registry_login() { metadata_token | docker login -u oauth2accesstoken --password-stdin "$1"; }
registry_logout() { docker logout "$1" > /dev/null 2>&1 || true; }

# 색상마다 management 포트를 VM의 127.0.0.1에 따로 게시한다. compose.yaml의 ports와 같아야 한다.
health_port() {
    case "$1" in
        blue) echo 8081 ;;
        green) echo 8082 ;;
        *) die "알 수 없는 색상입니다: $1" ;;
    esac
}

# 요청을 받고 있는 색상이다. 아직 배포한 적이 없으면 아무것도 출력하지 않는다.
active_color() {
    [ -f "$UPSTREAM_FILE" ] || return 0
    case "$(cat "$UPSTREAM_FILE")" in
        *app-blue:*) echo blue ;;
        *app-green:*) echo green ;;
    esac
}

env_value() {
    [ -f "$ENV_FILE" ] || return 0
    sed -n "s/^$1='\\(.*\\)'\$/\\1/p" "$ENV_FILE"
}

# dev.env의 키 하나를 바꾼다. 값에는 작은따옴표가 없어야 한다.
set_env_value() {
    (
        umask 077
        { grep -v "^$1=" "$ENV_FILE" || true; printf "%s='%s'\n" "$1" "$2"; } > "${ENV_FILE}.tmp"
    )
    mv "${ENV_FILE}.tmp" "$ENV_FILE"
}

write_settings() {
    local db_url="$1" db_username="$2" acme_ca="$3" pool_size="$4"
    (
        umask 077
        {
            printf "DB_URL='%s'\n" "$db_url"
            printf "DB_USERNAME='%s'\n" "$db_username"
            [ -z "$acme_ca" ] || printf "ACME_CA='%s'\n" "$acme_ca"
            [ -z "$pool_size" ] || printf "DB_POOL_SIZE='%s'\n" "$pool_size"
        } > "${SETTINGS_FILE}.tmp"
    )
    mv "${SETTINGS_FILE}.tmp" "$SETTINGS_FILE"
}

# 인자는 프로젝트, 유휴 색상에 띄울 새 이미지, 활성 색상의 이미지다. 활성 색상은 이미지를 그대로 둔다.
write_env() {
    local project="$1" blue_image="$2" green_image="$3" active_image="$4" token name value
    token="$(metadata_token)"
    (
        umask 077
        {
            printf "APP_BLUE_IMAGE='%s'\n" "$blue_image"
            printf "APP_GREEN_IMAGE='%s'\n" "$green_image"
            printf "APP_IMAGE='%s'\n" "$active_image"
            cat "$SETTINGS_FILE"
            while read -r name; do
                [ -n "$name" ] || continue
                value="$(secret "$project" "$token" "$name")"
                printf "%s='%s'\n" "$name" "$value"
            done < "${APP_DIR}/secrets.txt"
        } > "${ENV_FILE}.tmp"
    )
    mv "${ENV_FILE}.tmp" "$ENV_FILE"
}

wait_healthy() {
    local color="$1" port i=0
    port="$(health_port "$color")"
    # DB와 Redis에 연결하지 못하는 버전은 DOWN으로 응답하므로 이 확인을 통과해야만 전환한다.
    # 포트는 받고 응답하지 않는 앱에서 curl이 끝나지 않으면 시도 횟수 제한이 소용없으므로 시간을 제한한다.
    until curl -fsS --max-time 5 "http://127.0.0.1:${port}/actuator/health" > /dev/null 2>&1; do
        i=$((i + 1))
        [ "$i" -lt "$HEALTH_ATTEMPTS" ] || return 1
        sleep "$HEALTH_INTERVAL"
    done
}

# 전환하지 못한 유휴 색상을 내려 활성 색상만 남긴다.
discard_idle() {
    local idle="$1"
    compose logs --tail 50 "app-${idle}" >&2 || true
    compose rm -sf "app-${idle}" > /dev/null 2>&1 || true
}

# Caddy를 방금 만들었다면 관리 API가 뜰 때까지 재시도한다.
reload_caddy() {
    local i=0
    until compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile; do
        i=$((i + 1))
        [ "$i" -lt 10 ] || return 1
        sleep 1
    done
}

# Caddy는 reload할 때 요청을 끊지 않고 새 설정으로 바꾼다. 설정이 잘못되면 reload가 실패하고 이전 설정이 유지된다.
switch_upstream() {
    local idle="$1" previous=""
    [ ! -f "$UPSTREAM_FILE" ] || previous="$(cat "$UPSTREAM_FILE")"
    printf 'reverse_proxy app-%s:8080\n' "$idle" > "${UPSTREAM_FILE}.tmp"
    mv "${UPSTREAM_FILE}.tmp" "$UPSTREAM_FILE"

    if compose up -d --no-deps caddy && reload_caddy; then
        return 0
    fi

    if [ -n "$previous" ]; then
        printf '%s\n' "$previous" > "$UPSTREAM_FILE"
    else
        # 파일이 없으면 Caddyfile의 import가 실패해 Caddy가 재시작을 반복하므로 주석만 담은 파일을 남긴다.
        printf '# 활성 색상 없음\n' > "$UPSTREAM_FILE"
    fi
    return 1
}

deploy() {
    local project="$1" image="$2" registry="${2%%/*}" active idle active_image blue_image green_image
    shift 2
    # 로컬 deploy.sh와 GitHub Actions가 동시에 배포하면 같은 유휴 색상을 서로 다시 만든다. VM에서 배포는 하나만 실행한다.
    if command -v flock > /dev/null; then
        exec 9> /var/lock/mariajou-deploy.lock
        flock -n 9 || die "다른 배포가 실행 중입니다. 끝난 뒤 다시 실행하세요"
    fi
    # 인자가 더 있으면 로컬 deploy.sh가 보낸 DB 접속 값이다. 없으면 이전 배포의 값을 그대로 쓴다.
    local has_settings=false
    [ "$#" -eq 0 ] || has_settings=true

    install -d -m 755 "${APP_DIR}/caddy"
    install -m 644 "${UPLOAD_DIR}/compose.yaml" "${UPLOAD_DIR}/secrets.txt" "$APP_DIR/"
    install -m 644 "${UPLOAD_DIR}/Caddyfile" "${APP_DIR}/caddy/"
    install -m 700 "${UPLOAD_DIR}/remote.sh" "$APP_DIR/"
    if [ -f "${UPLOAD_DIR}/server-ca.pem" ]; then
        # 앱 컨테이너는 root가 아닌 사용자라서 인증서를 읽을 수 있어야 한다.
        install -d -m 755 "${APP_DIR}/certs"
        install -m 644 "${UPLOAD_DIR}/server-ca.pem" "${APP_DIR}/certs/"
    fi
    rm -rf "$UPLOAD_DIR"

    if [ "$has_settings" = true ]; then
        write_settings "$@"
    elif [ ! -f "$SETTINGS_FILE" ]; then
        die "DB 접속 값이 없습니다. 이 VM에서 처음 배포하거나 DB를 다시 만들었다면 로컬에서 infra/scripts/deploy.sh를 실행하세요"
    fi

    active="$(active_color)"
    idle=blue
    [ "$active" != blue ] || idle=green

    # 활성 색상의 이미지는 그대로 두고 유휴 색상만 새 이미지로 바꾼다. 처음 배포하면 안 쓰는 색상도 같은 이미지로 채운다.
    blue_image="$image"
    green_image="$image"
    active_image="$image"
    if [ -n "$active" ]; then
        active_image="$(env_value "APP_$(printf '%s' "$active" | tr '[:lower:]' '[:upper:]')_IMAGE")"
        [ -n "$active_image" ] || die "활성 색상(${active})의 이미지를 dev.env에서 찾지 못했습니다"
        if [ "$active" = blue ]; then blue_image="$active_image"; else green_image="$active_image"; fi
    fi

    write_env "$project" "$blue_image" "$green_image" "$active_image"

    trap 'registry_logout "'"$registry"'"' EXIT
    registry_login "$registry"
    # 이미지를 받지 못하면 아무것도 바꾸지 않고 중단한다.
    compose pull "app-${idle}"

    compose up -d --remove-orphans redis
    compose up -d --force-recreate --no-deps "app-${idle}"

    if ! wait_healthy "$idle"; then
        discard_idle "$idle"
        die "새 버전(${idle})이 정상 상태가 되지 않아 전환하지 않았습니다. 이전 버전(${active:-없음})이 계속 요청을 받습니다"
    fi

    if ! switch_upstream "$idle"; then
        discard_idle "$idle"
        die "Caddy 전환에 실패해 이전 버전(${active:-없음})을 유지합니다"
    fi

    if [ -n "$active" ]; then
        # 이전 색상은 진행 중인 요청을 마친 뒤 종료한다. 대기 시간은 compose.yaml의 stop_grace_period를 따른다.
        compose stop "app-${active}"
        compose rm -f "app-${active}" > /dev/null
    fi
    set_env_value APP_IMAGE "$image"

    # 실행 중이 아닌 이미지는 지워 디스크가 차지 않게 한다.
    docker image prune -af > /dev/null
    echo "✓ 배포했습니다: ${image} (${idle})"
}

import_catalog() {
    local data="${APP_DIR}/import-data"
    rm -rf "$data"
    install -d -m 755 "$data"
    cp -R "${UPLOAD_DIR}/bjcp" "${UPLOAD_DIR}/x-wines" "$data/"
    chmod -R a+rX "$data"
    rm -rf "$UPLOAD_DIR"

    compose run --rm import-catalog
    rm -rf "$data"
}

main() {
    local command="${1:-}"
    shift || true
    case "$command" in
        deploy) deploy "$@" ;;
        import) import_catalog ;;
        *) die "사용법: remote.sh deploy|import" ;;
    esac
}

# 테스트에서 함수만 불러 쓸 수 있게, 직접 실행했을 때만 main을 호출한다.
if [ "${BASH_SOURCE[0]}" = "$0" ]; then
    main "$@"
fi
