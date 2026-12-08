#!/usr/bin/env bash
# k6 VM을 만들고, k6 스크립트를 실행하고, 지운다.
# 사용법: loadgen.sh up | run <k6 스크립트 파일명> | down
#   up: k6 VM을 만들고 시작 스크립트가 끝나기를 기다린다. 테스트용 JWKS를 서빙하고, 호스트 지표를 Grafana Cloud로 보낸다.
#   run: k6/ 디렉터리를 올려 스크립트를 실행한다. BASE_URL 환경변수로 대상을 바꾼다. 결과는 Grafana Cloud로 보낸다.
#   down: k6 VM을 지운다. 앱이 테스트 JWKS를 쓰고 있으면 먼저 loadtest-auth.sh off를 실행해야 한다.
source "$(dirname "$0")/common.sh"

case "${1:-}" in
    up)
        tf_init loadgen
        tf loadgen apply
        wait_for_k6
        ;;
    run)
        script="${2:?사용법: loadgen.sh run <k6 스크립트 파일명> (예: gathering-join-spike.js)}"
        [ -f "${ROOT}/k6/${script}" ] || die "k6/${script} 파일이 없습니다"
        wait_for_k6
        remote_dir="/tmp/mariajou-k6-$(date +%s)-$$"
        k6_ssh "mkdir -m 700 '${remote_dir}'"
        gc compute scp --zone "$ZONE" --tunnel-through-iap --ssh-key-expire-after="$SSH_KEY_TTL" --recurse \
            "${ROOT}/k6/lib" "${ROOT}/k6/"*.js "${K6_VM}:${remote_dir}/"
        # 비밀값은 VM의 서비스 계정이 k6-run에서 직접 읽는다. 명령 인자에는 대상 주소와 스크립트 이름만 남는다.
        k6_ssh "BASE_URL='${BASE_URL:-https://mariajou.duckdns.org}' k6-run '${remote_dir}/${script}' ${*:3}"
        ;;
    down)
        # 앱이 이미 없으면 접속에 실패하므로 확인하지 못한 채로 지운다.
        # off의 재배포가 실패하면 settings.env에서는 지워졌어도 실행 중인 앱은 테스트 JWKS(http)를 쓰므로 컨테이너도 확인한다.
        if vm_ssh "sudo grep -q '^GOOGLE_JWKS_URI=' /opt/mariajou/settings.env ||
            sudo docker ps -q | xargs -r sudo docker inspect --format '{{json .Config.Env}}' | grep -q 'GOOGLE_JWKS_URI=http://'" > /dev/null 2>&1; then
            die "앱이 아직 테스트 JWKS를 쓰고 있습니다. loadtest-auth.sh off를 먼저 실행하세요"
        fi
        tf_init loadgen
        tf loadgen destroy
        ;;
    *) die "사용법: loadgen.sh up|run <k6 스크립트 파일명>|down" ;;
esac
