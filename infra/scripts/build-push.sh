#!/usr/bin/env bash
# 현재 작업 트리를 이미지로 빌드해 Artifact Registry에 push한다. 로컬 deploy.sh와 GitHub Actions가 함께 쓴다.
# 사용법: build-push.sh <이미지 태그>
source "$(dirname "$0")/common.sh"

tag="${1:?사용법: build-push.sh <이미지 태그>}"
image="${IMAGE_REPOSITORY}:${tag}"

# 자격 증명이 Docker 설정에 남지 않게 push한 뒤 로그아웃한다.
trap 'docker logout "$REGISTRY" > /dev/null 2>&1 || true' EXIT
gcloud auth print-access-token | docker login -u oauth2accesstoken --password-stdin "$REGISTRY"
log "이미지를 빌드해 push합니다: ${image}"
# provenance 매니페스트는 태그 없는 항목으로 저장소에 쌓이므로 만들지 않는다.
docker buildx build --platform linux/amd64 --provenance=false --push -t "$image" "$ROOT"
