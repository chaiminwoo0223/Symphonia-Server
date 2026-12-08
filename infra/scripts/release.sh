#!/usr/bin/env bash
# Artifact Registry에 있는 이미지를 VM에 배포한다. 새 버전을 유휴 색상으로 띄워 헬스를 확인한 뒤 요청을 넘기므로 앱이 끊기지 않는다.
# 사용법: release.sh <이미지 태그>
#   REDEPLOY_ONLY=true를 지정하면 이 태그가 지금 실행 중인 이미지일 때만 배포한다(loadtest-auth.sh).
#   JWKS_SWITCH에 주소를 지정하면 구글 ID 토큰을 검증할 JWKS를 그 주소로, google을 지정하면 구글로 바꿔 배포한다(loadtest-auth.sh).
#   DB_URL, DB_USERNAME, SERVER_CA_FILE을 지정하면 VM의 DB 접속 값을 바꾼다(로컬 deploy.sh). 지정하지 않으면 이전 배포의 값을 그대로 쓴다(GitHub Actions).
source "$(dirname "$0")/common.sh"

tag="${1:?사용법: release.sh <이미지 태그>}"
image="${IMAGE_REPOSITORY}:${tag}"

# 없는 이미지를 지정하면 VM에 접속하기 전에 멈춘다. 되돌릴 때 태그를 잘못 입력한 경우도 여기서 걸린다.
gc artifacts docker images describe "$image" > /dev/null 2>&1 ||
    die "Artifact Registry에 이미지가 없습니다: ${image}"

wait_for_vm

files=("${ROOT}/deploy/dev/compose.yaml" "${ROOT}/deploy/dev/Caddyfile" "${ROOT}/deploy/dev/remote.sh" "${ROOT}/deploy/dev/alloy/config.alloy" "${INFRA}/secrets.txt")
settings=()
if [ -n "${DB_URL:-}" ]; then
    [ -n "${DB_USERNAME:-}" ] && [ -n "${SERVER_CA_FILE:-}" ] || die "DB_URL을 지정하면 DB_USERNAME과 SERVER_CA_FILE도 필요합니다"
    # 연결 풀 크기는 DB 사양을 바꿀 때만 지정한다. 비워 두면 앱의 기본값을 쓴다.
    case "${DB_POOL_SIZE:-}" in *[!0-9]*) die "DB_POOL_SIZE는 숫자여야 합니다: ${DB_POOL_SIZE}" ;; esac
    files+=("$SERVER_CA_FILE")
    settings=("'${DB_URL}'" "'${DB_USERNAME}'" "'${ACME_CA:-}'" "'${DB_POOL_SIZE:-}'")
fi

trap cleanup_upload EXIT
upload "${files[@]}"
vm_ssh "sudo env UPLOAD_DIR='${REMOTE_UPLOAD_DIR}' REDEPLOY_ONLY='${REDEPLOY_ONLY:-false}' JWKS_SWITCH='${JWKS_SWITCH:-}' bash '${REMOTE_UPLOAD_DIR}/remote.sh' deploy '${PROJECT_ID}' '${image}' ${settings[*]:-}"
