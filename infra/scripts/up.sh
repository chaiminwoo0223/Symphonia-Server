#!/usr/bin/env bash
# persistent와 app을 만든다. Terraform이 계획을 보여 주고 확인을 받은 뒤에 적용한다.
source "$(dirname "$0")/common.sh"

"${INFRA}/scripts/bootstrap.sh"

tf_init persistent

# DB 사용자를 만들기 전에 비밀번호가 등록돼 있어야 해서, secret부터 만든다.
# 일부만 만들어진 채 중단됐어도 빠진 것을 채우도록 매번 적용한다. 이미 모두 있으면 변경 없이 끝난다.
log "secret을 먼저 적용합니다"
TF_VAR_db_password="unused" tf persistent apply -target=google_secret_manager_secret.app
"${INFRA}/scripts/secrets.sh"

log "persistent를 적용합니다"
export_db_password
tf persistent apply

log "app을 적용합니다"
tf_init app
tf app apply

log "완료했습니다. DuckDNS의 IP를 $(tf persistent output -raw app_ip)로 바꾼 뒤 deploy.sh를 실행하세요. GitHub Actions 배포를 쓰려면 sync-github.sh도 실행하세요"
