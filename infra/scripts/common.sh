#!/usr/bin/env bash
# infra 스크립트가 함께 쓰는 설정과 함수다. 직접 실행하지 않고 source한다. macOS의 bash 3.2에서 동작해야 한다.
set -euo pipefail

# 다른 프로젝트를 실수로 지우지 않도록, gcloud의 현재 설정을 따르지 않고 항상 명시하게 한다.
: "${PROJECT_ID:?PROJECT_ID 환경변수에 dev 전용 GCP 프로젝트 ID를 지정하세요}"
REGION="${REGION:-asia-northeast3}"
ZONE="${ZONE:-asia-northeast3-a}"
NAME="mariajou-dev"
STATE_BUCKET="${PROJECT_ID}-tfstate"
APP_VM="${NAME}-app"
K6_VM="${NAME}-k6"
REGISTRY="${REGION}-docker.pkg.dev"
# persistent의 image_repository 출력과 같은 값이다. Terraform 상태 없이도 GitHub Actions가 이미지 주소를 알 수 있다.
IMAGE_REPOSITORY="${REGISTRY}/${PROJECT_ID}/${NAME}/symphonia"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
INFRA="${ROOT}/infra"

export TF_VAR_project_id="$PROJECT_ID" TF_VAR_region="$REGION" TF_VAR_zone="$ZONE"
# 출력을 버리는 조회에서 gcloud가 확인 질문을 하면 보이지 않은 채 입력을 기다리므로, 질문하지 않게 한다.
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

log() { printf '==> %s\n' "$*"; }
die() { printf '✗ %s\n' "$*" >&2; exit 1; }

gc() { gcloud --project "$PROJECT_ID" "$@"; }

tf() {
    local module="$1"
    shift
    terraform -chdir="${INFRA}/${module}" "$@"
}

tf_init() {
    tf "$1" init -input=false -reconfigure -backend-config="bucket=${STATE_BUCKET}" > /dev/null
}

bucket_exists() { gc storage buckets describe "gs://${STATE_BUCKET}" > /dev/null 2>&1; }

# 초기화한 모듈의 상태에 리소스가 남아 있는지 확인한다.
# 조회 실패를 "없음"으로 보면 teardown.sh가 리소스를 남긴 채 상태를 지울 수 있어, 상태가 없는 경우가 아니면 중단한다.
has_resources() {
    local list
    if ! list="$(tf "$1" state list 2>&1)"; then
        case "$list" in
            *"No state file was found"*) return 1 ;;
        esac
        die "$1의 상태를 읽지 못했습니다: ${list}"
    fi
    [ -n "$list" ]
}

db_instance() { gc sql instances list --filter="name~^${NAME}-db-" --format='value(name)'; }

secret_exists() { gc secrets describe "$1" > /dev/null 2>&1; }

# 조회에 실패하면 중단한다. 실패를 "버전 없음"으로 보면 secrets.sh가 기존 값에 새 버전을 등록해 GATHERING_MASTER_KEY 같은 키가 바뀐다.
# 호출자가 조건식에서 쓰므로 반환값 대신 die로 실패를 알린다.
secret_has_version() {
    local versions
    versions="$(gc secrets versions list "$1" --filter='state=ENABLED' --format='value(name)')" ||
        die "secret의 버전을 조회하지 못했습니다: $1"
    [ -n "$versions" ]
}

secret_value() { gc secrets versions access latest --secret="$1"; }

# destroy와 보호 해제에는 비밀번호가 쓰이지 않지만, 변수 값은 있어야 한다.
export_db_password() {
    if secret_exists DB_PASSWORD && secret_has_version DB_PASSWORD; then
        TF_VAR_db_password="$(secret_value DB_PASSWORD)"
    else
        TF_VAR_db_password="unused"
    fi
    export TF_VAR_db_password
}

# OS Login에 등록한 SSH 공개 키가 계정에 계속 남지 않게 만료 시간을 둔다.
SSH_KEY_TTL=1h

vm_ssh() {
    gc compute ssh "$APP_VM" --zone "$ZONE" --tunnel-through-iap --ssh-key-expire-after="$SSH_KEY_TTL" --command "$1"
}

k6_ssh() {
    gc compute ssh "$K6_VM" --zone "$ZONE" --tunnel-through-iap --ssh-key-expire-after="$SSH_KEY_TTL" --command "$1"
}

# 시작 스크립트가 k6, Alloy, 테스트 JWKS 서버를 준비할 때까지 기다린다.
wait_for_k6() {
    local i=0
    log "k6 VM의 시작 스크립트가 끝나기를 기다립니다"
    until k6_ssh 'command -v k6 && test -f /opt/loadtest/public/jwks.json && systemctl is-active --quiet loadtest-jwks && systemctl is-active --quiet alloy' > /dev/null 2>&1; do
        i=$((i + 1))
        [ "$i" -lt 60 ] || die "k6 VM이 준비되지 않았습니다. 'sudo journalctl -u google-startup-scripts'를 확인하세요"
        /bin/sleep 10
    done
}

# 시작 스크립트가 Docker 설치를 마칠 때까지 기다린다.
wait_for_vm() {
    local i=0
    log "VM의 시작 스크립트가 끝나기를 기다립니다"
    until vm_ssh 'sudo test -d /opt/mariajou && sudo docker compose version' > /dev/null 2>&1; do
        i=$((i + 1))
        [ "$i" -lt 40 ] || die "VM이 준비되지 않았습니다. 'sudo journalctl -u google-startup-scripts'를 확인하세요"
        /bin/sleep 10
    done
}

# 로컬 파일을 VM의 실행별 임시 디렉터리에 올리고 그 경로를 REMOTE_UPLOAD_DIR에 담는다. 인자는 로컬 경로 목록이다.
# 로컬과 GitHub Actions의 배포가 업로드를 잠금보다 먼저 실행하므로, 실행마다 디렉터리를 분리해 서로의 파일을 지우지 않게 한다.
upload() {
    REMOTE_UPLOAD_DIR="/tmp/mariajou-upload-$(date +%s)-$$-${RANDOM}"
    # 로컬과 GitHub Actions는 다른 사용자로 접속하므로, 실패한 실행이 남긴 하루 지난 디렉터리를 소유자와 무관하게 지운다.
    vm_ssh "sudo find /tmp -maxdepth 1 -name 'mariajou-upload-*' -mmin +1440 -exec rm -rf {} + ; mkdir -m 700 '${REMOTE_UPLOAD_DIR}'"
    gc compute scp --zone "$ZONE" --tunnel-through-iap --ssh-key-expire-after="$SSH_KEY_TTL" --recurse \
        "$@" "${APP_VM}:${REMOTE_UPLOAD_DIR}/"
}

# 실행이 끝나거나 실패한 뒤 이번 실행의 업로드 디렉터리를 지운다. remote.sh가 이미 지웠다면 아무것도 하지 않는다.
cleanup_upload() {
    [ -z "${REMOTE_UPLOAD_DIR:-}" ] || vm_ssh "sudo rm -rf '${REMOTE_UPLOAD_DIR}'" > /dev/null 2>&1 || true
}
