#!/usr/bin/env bash
# 부하 테스트 동안 dev 앱이 구글 ID 토큰을 k6 VM의 테스트 JWKS로 검증하게 바꾸거나 되돌린다.
# 사용법: loadtest-auth.sh on|off
#   on: loadgen.sh up으로 k6 VM을 만든 뒤 실행한다. 앱 VM에서 테스트 JWKS에 닿는지 확인하고, 현재 이미지를 블루그린으로 다시 배포해 적용한다.
#   off: 테스트가 끝나면 loadgen.sh down보다 먼저 실행한다. 구글의 JWKS로 되돌린다. 되돌리지 않으면 실제 구글 로그인이 실패한다.
source "$(dirname "$0")/common.sh"

JWKS_PORT=8000
APP_DIR_ON_VM=/opt/mariajou

# 지금 실행 중인 이미지의 태그다. 같은 이미지를 다시 배포해 환경변수만 바꾼다.
# 태그를 읽은 뒤 다른 배포가 끝날 수 있으므로, 다시 배포할 때 REDEPLOY_ONLY로 VM의 배포 잠금 안에서 태그를 다시 확인한다.
current_tag() {
    local line image
    line="$(vm_ssh "sudo grep '^APP_IMAGE=' '${APP_DIR_ON_VM}/dev.env'")" ||
        die "VM에서 현재 이미지를 찾지 못했습니다. 먼저 deploy.sh로 배포하세요"
    image="${line#APP_IMAGE=\'}"
    image="${image%\'}"
    printf '%s' "${image##*:}"
}

set_jwks() {
    vm_ssh "sudo bash '${APP_DIR_ON_VM}/remote.sh' set-jwks '$1'"
}

case "${1:-}" in
    on)
        ip="$(gc compute instances describe "$K6_VM" --zone "$ZONE" --format='value(networkInterfaces[0].networkIP)')" ||
            die "k6 VM을 찾지 못했습니다. loadgen.sh up을 먼저 실행하세요"
        url="http://${ip}:${JWKS_PORT}/jwks.json"
        # 앱이 JWKS를 읽지 못하면 모든 참여 요청이 503이 되므로, 바꾸기 전에 앱 VM에서 닿는지 확인한다.
        vm_ssh "curl -fsS --max-time 5 '${url}' > /dev/null" ||
            die "앱 VM에서 ${url}에 닿지 않습니다. k6 VM의 시작 스크립트와 방화벽을 확인하세요"
        tag="$(current_tag)"
        set_jwks "$url"
        log "테스트 JWKS(${url})로 ${tag}를 다시 배포합니다"
        REDEPLOY_ONLY=true "${INFRA}/scripts/release.sh" "$tag"
        ;;
    off)
        tag="$(current_tag)"
        set_jwks ""
        log "구글 JWKS로 되돌려 ${tag}를 다시 배포합니다"
        REDEPLOY_ONLY=true "${INFRA}/scripts/release.sh" "$tag"
        ;;
    *) die "사용법: loadtest-auth.sh on|off" ;;
esac
