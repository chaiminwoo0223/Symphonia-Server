#!/usr/bin/env bash
# GitHub의 dev environment를 만들고, 배포 워크플로(deploy-dev.yml)가 쓰는 변수를 persistent의 출력으로 맞춘다.
# up.sh가 persistent를 새로 만들 때마다 Workload Identity Federation 풀의 이름이 바뀌므로, up.sh 뒤에 실행한다.
source "$(dirname "$0")/common.sh"

command -v gh > /dev/null || die "gh가 필요합니다"

tf_init persistent
repo="$(tf persistent output -raw github_repository)"
provider="$(tf persistent output -raw workload_identity_provider)"
service_account="$(tf persistent output -raw deploy_service_account_email)"
branch="$(tf persistent output -raw github_deploy_branch)"
[ -n "$provider" ] && [ -n "$service_account" ] || die "배포 권한 출력이 비어 있습니다. up.sh를 먼저 실행하세요"

# 다른 계정으로 로그인돼 있으면 환경이나 변수를 엉뚱한 저장소에 쓰거나 권한 오류로 중단되므로, 쓰기 전에 계정과 권한을 확인한다.
account="$(gh api user --jq .login)"
[ "$(gh api "repos/${repo}" --jq .permissions.admin)" = true ] || die "gh 계정 ${account}에게 ${repo}의 admin 권한이 없습니다"
log "gh 계정 ${account}로 ${repo}의 dev environment를 맞춥니다"

# 배포 브랜치가 아닌 곳에서 실행한 워크플로는 이 environment의 변수를 읽지 못한다.
gh api -X PUT "repos/${repo}/environments/dev" --input - > /dev/null <<'JSON'
{"deployment_branch_policy":{"protected_branches":false,"custom_branch_policies":true}}
JSON
policies="$(gh api "repos/${repo}/environments/dev/deployment-branch-policies" --jq '.branch_policies[] | select(.type == "branch") | .name')"
if ! grep -qx "$branch" <<< "$policies"; then
    gh api -X POST "repos/${repo}/environments/dev/deployment-branch-policies" -f name="$branch" -f type=branch > /dev/null
fi

set_variable() { gh variable set "$1" --repo "$repo" --env dev --body "$2"; }
set_variable GCP_PROJECT_ID "$PROJECT_ID"
set_variable GCP_WORKLOAD_IDENTITY_PROVIDER "$provider"
set_variable GCP_SERVICE_ACCOUNT "$service_account"

log "변수를 맞췄습니다"
