#!/usr/bin/env bash
# 값이 없는 secret에만 첫 버전을 등록한다. 이미 있는 값은 바꾸지 않는다.
# 내부 비밀값은 만들어 넣고, 외부 서비스에서 발급받은 값은 입력받는다. 값은 화면과 명령 인자에 남기지 않는다.
source "$(dirname "$0")/common.sh"

add_version() { printf '%s' "$2" | gc secrets versions add "$1" --data-file=- > /dev/null; }

while read -r secret <&3; do
    [ -n "$secret" ] || continue
    secret_exists "$secret" || die "secret이 없습니다: ${secret}. up.sh를 먼저 실행하세요"
    secret_has_version "$secret" && continue

    case "$secret" in
        DB_PASSWORD | REDIS_PASSWORD) value="$(openssl rand -hex 24)" ;;
        JWT_SECRET) value="$(openssl rand -base64 48 | tr -d '\n')" ;;
        GATHERING_MASTER_KEY) value="$(openssl rand -base64 32)" ;;
        FCM_SERVICE_ACCOUNT)
            # base64로 인코딩한 키가 터미널의 한 줄 입력 한도(1024바이트)보다 길어서 파일 경로를 입력받는다.
            read -r -p "FCM 서비스 계정 키 JSON 파일의 경로를 입력하세요: " key_file
            [ -f "$key_file" ] || die "파일이 없습니다: ${key_file}"
            value="$(base64 < "$key_file" | tr -d '\n')"
            ;;
        *)
            read -r -s -p "${secret} 값을 입력하세요: " value
            echo
            ;;
    esac

    [ -n "$value" ] || die "빈 값은 등록할 수 없습니다: ${secret}"
    case "$value" in *"'"*) die "작은따옴표가 든 값은 쓸 수 없습니다: ${secret}" ;; esac
    add_version "$secret" "$value"
    log "등록했습니다: ${secret}"
done 3< "${INFRA}/secrets.txt"
