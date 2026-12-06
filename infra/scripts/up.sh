#!/usr/bin/env bash
# persistent와 app을 만든다. Terraform이 계획을 보여 주고 확인을 받은 뒤에 적용한다.
source "$(dirname "$0")/common.sh"

"${INFRA}/scripts/bootstrap.sh"

tf_init persistent

# DB 사용자를 만들기 전에 비밀번호가 등록돼 있어야 해서, 처음 한 번은 secret부터 만든다.
# secret은 한 번에 모두 만들어지므로 DB_PASSWORD의 존재로 판단한다. 버전 조회는 secret이 있어야 가능하다.
if ! secret_exists DB_PASSWORD; then
    log "secret을 먼저 만듭니다"
    TF_VAR_db_password="unused" tf persistent apply -target=google_secret_manager_secret.app
fi
"${INFRA}/scripts/secrets.sh"

log "persistent를 적용합니다"
export_db_password
tf persistent apply

log "app을 적용합니다"
tf_init app
tf app apply

log "완료했습니다. DuckDNS의 IP를 $(tf persistent output -raw app_ip)로 바꾼 뒤 deploy.sh를 실행하세요"
