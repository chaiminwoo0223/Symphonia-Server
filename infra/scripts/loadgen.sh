#!/usr/bin/env bash
# k6 VM을 만들고, k6 스크립트를 실행하고, 지운다.
# 사용법: loadgen.sh up | run <k6 스크립트 파일명> | down
#   up: k6 VM을 만들고 시작 스크립트가 끝나기를 기다린다. 테스트용 JWKS를 서빙하고, 호스트 지표를 Grafana Cloud로 보낸다.
#   run: k6/ 디렉터리를 올려 스크립트를 실행한다. BASE_URL 환경변수로 대상을 바꾼다. 결과는 Grafana Cloud로 보낸다.
#   down: k6 VM을 지운다. 앱이 테스트 JWKS를 쓰고 있으면 먼저 loadtest-auth.sh off를 실행해야 한다.
source "$(dirname "$0")/common.sh"

# 원격 셸이 인자를 다시 나누거나 해석하지 않도록 작은따옴표로 감싼다. bash 3.2의 printf %q는 한글을 바이트 단위로 이스케이프할 수 있어 쓰지 않는다.
quote() {
    printf "'%s'" "$(printf '%s' "$1" | sed "s/'/'\\\\''/g")"
}

# 앱이 테스트 JWKS를 쓰는지 출력한다(in-use, unused). off의 재배포가 실패하면 settings.env에서는 지워졌어도 실행 중인 앱은 테스트 JWKS(http)를 쓰므로 컨테이너도 확인한다.
# 중간 조회가 실패하면 아무 판정도 출력하지 않고 실패한다.
jwks_usage() {
    vm_ssh 'set -e
        if sudo test -f /opt/mariajou/settings.env; then
            found=0
            sudo grep -q "^GOOGLE_JWKS_URI=" /opt/mariajou/settings.env || found=$?
            if [ "$found" -eq 0 ]; then echo in-use; exit 0; fi
            [ "$found" -eq 1 ]
        fi
        if command -v docker > /dev/null; then
            ids="$(sudo docker ps -q)"
            if [ -n "$ids" ]; then
                envs="$(sudo docker inspect --format "{{json .Config.Env}}" $ids)"
                case "$envs" in *GOOGLE_JWKS_URI=http://*) echo in-use; exit 0 ;; esac
            fi
        fi
        echo unused'
}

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
        extra=""
        for arg in "${@:3}"; do
            extra="${extra} $(quote "$arg")"
        done
        k6_ssh "BASE_URL=$(quote "${BASE_URL:-https://mariajou.duckdns.org}") k6-run '${remote_dir}/${script}'${extra}"
        ;;
    down)
        # 접속 실패를 "앱 없음"으로 보지 않도록, VM이 있는지는 접속과 따로 조회한다.
        app_vm="$(gc compute instances list --filter="name=${APP_VM}" --format='value(name)')" ||
            die "앱 VM이 있는지 조회하지 못해 k6 VM을 지우지 않습니다"
        if [ -n "$app_vm" ]; then
            usage="$(jwks_usage)" ||
                die "앱이 테스트 JWKS를 쓰는지 확인하지 못해 k6 VM을 지우지 않습니다. 앱 VM에 접속할 수 없다면 down.sh로 앱을 먼저 지우세요"
            [ "$usage" = unused ] || die "앱이 아직 테스트 JWKS를 쓰고 있습니다. loadtest-auth.sh off를 먼저 실행하세요"
        fi
        tf_init loadgen
        tf loadgen destroy
        ;;
    *) die "사용법: loadgen.sh up|run <k6 스크립트 파일명>|down" ;;
esac
