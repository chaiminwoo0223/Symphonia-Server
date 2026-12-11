#!/usr/bin/env bash
# VM에서 root로 실행한다. infra/scripts가 올린 뒤 호출하므로 직접 실행하지 않는다.
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/mariajou}"
# infra/scripts의 upload가 실행마다 만든 디렉터리다. 다른 배포의 업로드와 섞이지 않게 기본값을 두지 않고, 파일을 받는 명령(deploy, import)이 필요할 때 확인한다.
UPLOAD_DIR="${UPLOAD_DIR:-}"
ENV_FILE="${APP_DIR}/dev.env"
# 로컬 deploy.sh만 쓰는 DB 접속 값이다. GitHub Actions의 배포는 이 값을 다시 받지 않고 그대로 쓴다.
SETTINGS_FILE="${APP_DIR}/settings.env"
# 활성 색상의 reverse_proxy 한 줄이다. Caddy가 이 파일로 요청을 보낼 색상을 정한다.
UPSTREAM_FILE="${APP_DIR}/caddy/active-upstream.caddy"
# 가장 최근 배포의 출력이다. 연결이 끊긴 뒤의 진행 상황은 이 파일로 확인한다.
LOG_FILE="${LOG_FILE:-/var/log/mariajou-deploy.log}"
LOCK_FILE="${LOCK_FILE:-/var/lock/mariajou-deploy.lock}"
HEALTH_ATTEMPTS="${HEALTH_ATTEMPTS:-60}"
HEALTH_INTERVAL="${HEALTH_INTERVAL:-3}"
# 전환한 뒤 새 색상이 계속 정상인지 확인하는 횟수다. 확인 간격은 HEALTH_INTERVAL이라 기본값은 30초다.
SETTLE_CHECKS="${SETTLE_CHECKS:-10}"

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
            printf "GCP_PROJECT_ID='%s'\n" "$project"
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

# 전환한 직후 새 색상이 계속 정상인지 확인한다. 이전 색상이 아직 실행 중이므로, 실패하면 요청을 되돌릴 수 있다.
confirm_stable() {
    local port i
    port="$(health_port "$1")"
    for ((i = 0; i < SETTLE_CHECKS; i++)); do
        curl -fsS --max-time 5 "http://127.0.0.1:${port}/actuator/health" > /dev/null 2>&1 || return 1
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
# 요청을 보낼 색상을 바꾸고, 실패하면 파일을 이전 내용으로 되돌린다.
route_to() {
    local color="$1" previous=""
    [ ! -f "$UPSTREAM_FILE" ] || previous="$(cat "$UPSTREAM_FILE")"
    printf 'reverse_proxy app-%s:8080\n' "$color" > "${UPSTREAM_FILE}.tmp"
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

# 새 Caddyfile은 전환 직전에 반영한다. 헬스 확인에 실패한 배포가 Caddy를 재시작할 때 읽는 파일을 바꾸지 않게 한다.
promote_caddyfile() {
    local caddyfile="${APP_DIR}/caddy/Caddyfile"
    rm -f "${caddyfile}.prev"
    [ ! -f "$caddyfile" ] || cp -p "$caddyfile" "${caddyfile}.prev"
    mv "${caddyfile}.next" "$caddyfile"
}

restore_caddyfile() {
    local caddyfile="${APP_DIR}/caddy/Caddyfile"
    [ ! -f "${caddyfile}.prev" ] || mv "${caddyfile}.prev" "$caddyfile"
}

# 이전 배포가 파일만 바꾸고 reload하기 전에 멈췄다면 파일과 Caddy가 어긋나 있다. 이대로 활성 색상을 판단하면 요청을 받는 색상을 다시 만들므로, 파일 기준으로 Caddy를 먼저 맞춘다.
sync_caddy() {
    local running
    [ -f "$UPSTREAM_FILE" ] && [ -f "$ENV_FILE" ] && [ -f "${APP_DIR}/compose.yaml" ] || return 0
    running="$(compose ps --status running --services 2> /dev/null || true)"
    grep -qx caddy <<< "$running" || return 0
    reload_caddy || echo "! Caddy를 설정 파일과 맞추지 못했습니다. 활성 색상이 실제 요청 경로와 다를 수 있습니다" >&2
}

# 배포가 끝나거나 중단될 때 EXIT에서 정리할 값이다. 함수의 지역 변수는 trap이 실행될 때 보이지 않을 수 있어 전역으로 둔다.
DEPLOY_REGISTRY=""
TEST_JWKS_PENDING=false

# 전환하지 못한 배포가 저장한 테스트 JWKS는 다음 배포에 적용되지 않게 지운다.
cleanup_deploy() {
    [ "$TEST_JWKS_PENDING" != true ] || set_jwks ""
    [ -z "$DEPLOY_REGISTRY" ] || registry_logout "$DEPLOY_REGISTRY"
}

require_upload_dir() { [ -n "$UPLOAD_DIR" ] || die "UPLOAD_DIR가 필요합니다"; }

deploy() {
    require_upload_dir
    local project="$1" image="$2" registry="${2%%/*}" active idle active_image blue_image green_image
    shift 2
    # 인자가 더 있으면 로컬 deploy.sh가 보낸 DB 접속 값이다. 없으면 이전 배포의 값을 그대로 쓴다.
    local has_settings=false
    [ "$#" -eq 0 ] || has_settings=true

    # 같은 이미지를 다시 배포하는 요청이면, 태그를 읽은 뒤 끝난 다른 배포를 이전 버전으로 되돌리지 않도록 잠금 안에서 확인한다.
    if [ "${REDEPLOY_ONLY:-false}" = true ] && [ "$(env_value APP_IMAGE)" != "$image" ]; then
        rm -rf "$UPLOAD_DIR"
        die "그 사이에 다른 이미지가 배포돼 다시 배포하지 않았습니다. 명령을 다시 실행하세요"
    fi

    # 파일을 바꾸기 전에 이전 배포가 남긴 어긋남부터 맞춘다.
    sync_caddy

    install -d -m 755 "${APP_DIR}/caddy"
    install -m 644 "${UPLOAD_DIR}/compose.yaml" "${UPLOAD_DIR}/secrets.txt" "$APP_DIR/"
    # Caddyfile은 전환 직전에 promote_caddyfile이 반영한다.
    install -m 644 "${UPLOAD_DIR}/Caddyfile" "${APP_DIR}/caddy/Caddyfile.next"
    install -m 700 "${UPLOAD_DIR}/remote.sh" "$APP_DIR/"
    install -d -m 755 "${APP_DIR}/alloy"
    install -m 644 "${UPLOAD_DIR}/config.alloy" "${APP_DIR}/alloy/config.alloy"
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

    # 인증 설정은 잠금을 잡고 이미지를 확인한 뒤에 바꾼다. 밖에서 바꾸면 중단한 요청의 값을 다른 배포가 적용한다.
    trap cleanup_deploy EXIT
    case "${JWKS_SWITCH:-}" in
        "") ;;
        google) set_jwks "" ;;
        *)
            TEST_JWKS_PENDING=true
            set_jwks "$JWKS_SWITCH"
            ;;
    esac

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

    DEPLOY_REGISTRY="$registry"
    registry_login "$registry"
    # 이미지를 받지 못하면 아무것도 바꾸지 않고 중단한다.
    compose pull "app-${idle}"

    compose up -d --remove-orphans redis
    compose up -d --force-recreate --no-deps "app-${idle}"

    if ! wait_healthy "$idle"; then
        discard_idle "$idle"
        die "새 버전(${idle})이 정상 상태가 되지 않아 전환하지 않았습니다. 이전 버전(${active:-없음})이 계속 요청을 받습니다"
    fi

    promote_caddyfile
    if ! route_to "$idle"; then
        restore_caddyfile
        # compose up이 Caddy를 다시 만들었다면 새 컨테이너는 유휴 색상을 가리킨 채 시작했고, 실패한 reload는 그 설정을 바꾸지 않는다.
        # 파일만 되돌려서는 실행 중인 Caddy가 이전 색상으로 돌아가지 않으므로, 되돌린 파일로 reload해 확인한 뒤에만 유휴 색상을 내린다.
        if ! reload_caddy; then
            die "Caddy 전환에 실패했고 실행 중인 Caddy를 이전 버전(${active:-없음})으로 되돌리지 못했습니다. 요청이 새 버전(${idle})으로 가고 있을 수 있어 내리지 않았습니다. Caddy를 확인하세요"
        fi
        discard_idle "$idle"
        die "Caddy 전환에 실패해 이전 버전(${active:-없음})을 유지합니다"
    fi

    # 이전 색상을 종료하기 전에 새 색상이 전환 뒤에도 정상인지 본다. 이전 색상은 종료하면 되돌릴 수 없다.
    if [ -n "$active" ] && ! confirm_stable "$idle"; then
        if route_to "$active"; then
            discard_idle "$idle"
            die "새 버전(${idle})이 전환 직후 정상 상태를 잃어 이전 버전(${active})으로 되돌렸습니다"
        fi
        die "새 버전(${idle})이 전환 직후 정상 상태를 잃었고 이전 버전(${active})으로도 되돌리지 못했습니다. 두 색상이 모두 실행 중이니 확인하세요"
    fi

    # 여기부터는 새 색상이 요청을 받으므로 바꾼 인증 설정을 유지한다.
    TEST_JWKS_PENDING=false

    if [ -n "$active" ]; then
        # 이전 색상은 진행 중인 요청을 마친 뒤 종료한다. 대기 시간은 compose.yaml의 stop_grace_period를 따른다.
        compose stop "app-${active}"
        compose rm -f "app-${active}" > /dev/null
    fi
    set_env_value APP_IMAGE "$image"

    # 지표와 로그 수집이 실패해도 배포는 이미 끝났으므로 경고만 남긴다. 설정 파일은 마운트라 컨테이너를 다시 만들어야 반영된다.
    compose up -d --force-recreate --no-deps alloy || echo "! Alloy를 시작하지 못했습니다. 지표와 로그가 Grafana Cloud로 가지 않습니다" >&2

    # 실행 중이 아닌 이미지는 지워 디스크가 차지 않게 한다.
    docker image prune -af > /dev/null
    echo "✓ 배포했습니다: ${image} (${idle})"
}

import_catalog() {
    require_upload_dir
    local data="${APP_DIR}/import-data"
    rm -rf "$data"
    install -d -m 755 "$data"
    cp -R "${UPLOAD_DIR}/bjcp" "${UPLOAD_DIR}/x-wines" "$data/"
    chmod -R a+rX "$data"
    rm -rf "$UPLOAD_DIR"

    compose run --rm import-catalog
    rm -rf "$data"
}

# 구글 ID 토큰을 검증할 JWKS 주소를 settings.env에 쓰거나(인자가 있을 때) 지운다(인자가 없을 때). 배포가 dev.env를 만들기 전에 호출한다.
# 로컬 deploy.sh가 DB 접속 값을 다시 쓰면 이 값도 사라져 구글 주소로 돌아가므로, 잊은 채로 남아도 안전한 쪽이다.
set_jwks() {
    local url="${1:-}"
    [ -f "$SETTINGS_FILE" ] || die "settings.env가 없습니다. 이 VM에서 먼저 배포하세요"
    case "$url" in *"'"*) die "작은따옴표가 든 주소는 쓸 수 없습니다" ;; esac
    (
        umask 077
        {
            grep -v '^GOOGLE_JWKS_URI=' "$SETTINGS_FILE" || true
            [ -z "$url" ] || printf "GOOGLE_JWKS_URI='%s'\n" "$url"
        } > "${SETTINGS_FILE}.tmp"
    )
    mv "${SETTINGS_FILE}.tmp" "$SETTINGS_FILE"
}

# 로컬 deploy.sh와 GitHub Actions가 동시에 배포하면 같은 유휴 색상을 서로 다시 만든다. VM에서 배포는 하나만 실행한다.
acquire_lock() {
    command -v flock > /dev/null || return 0
    exec 9> "$LOCK_FILE"
    flock -n 9 || die "다른 배포가 실행 중입니다. 끝난 뒤 다시 실행하세요"
}

# GNU tee의 -p는 출력 쪽 연결이 끊겨도 로그 파일에는 계속 쓴다. 지원하지 않는 tee(macOS)는 옵션 없이 쓴다.
tee_log() {
    if printf '' | tee -p /dev/null > /dev/null 2>&1; then tee -p "$LOG_FILE"; else tee "$LOG_FILE"; fi
}

# 전환 도중에 멈추면 Caddy가 가리키는 색상과 파일이 어긋난다. SSH가 끊기거나 Actions가 취소돼도 끝까지 실행하도록 HUP과 PIPE를 무시한다.
run_deploy() {
    acquire_lock
    (umask 077 && : > "$LOG_FILE")
    trap '' HUP PIPE
    deploy "$@" 2>&1 | tee_log
}

main() {
    local command="${1:-}"
    shift || true
    case "$command" in
        deploy) run_deploy "$@" ;;
        import) import_catalog ;;
        *) die "사용법: remote.sh deploy|import" ;;
    esac
}

# 테스트에서 함수만 불러 쓸 수 있게, 직접 실행했을 때만 main을 호출한다.
if [ "${BASH_SOURCE[0]}" = "$0" ]; then
    main "$@"
fi
