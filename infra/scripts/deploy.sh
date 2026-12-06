#!/usr/bin/env bash
# 현재 커밋의 이미지를 빌드해 push하고 VM에 배포한다. 새 환경의 첫 배포와 DB 접속 값을 바꿀 때 로컬에서 실행한다.
# 이후의 배포는 develop에 머지하면 GitHub Actions(deploy-dev.yml)가 같은 release.sh로 실행한다.
source "$(dirname "$0")/common.sh"

[ -z "$(git -C "$ROOT" status --porcelain)" ] || die "커밋하지 않은 변경이 있습니다. 이미지 태그가 내용을 가리키도록 커밋한 뒤 실행하세요"

tf_init persistent
# 빈 값이 VM의 설정을 덮어쓰면 compose 명령이 재배포 전까지 모두 실패하므로, 빌드 전에 확인한다.
export DB_URL DB_USERNAME
DB_URL="$(tf persistent output -raw db_url)" || die "db_url 출력을 읽지 못했습니다"
DB_USERNAME="$(tf persistent output -raw db_username)" || die "db_username 출력을 읽지 못했습니다"
[ -n "$DB_URL" ] && [ -n "$DB_USERNAME" ] || die "DB 설정 출력이 비어 있습니다"

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
export SERVER_CA_FILE="${work}/server-ca.pem"
tf persistent output -raw db_server_ca_cert > "$SERVER_CA_FILE"

tag="$(git -C "$ROOT" rev-parse --short=7 HEAD)"
"${INFRA}/scripts/build-push.sh" "$tag"
"${INFRA}/scripts/release.sh" "$tag"
