# GitHub Actions가 서비스 계정 키 없이 GCP에 접근하는 배포 권한이다.
# VM에 접속하는 권한(OS Login, IAP 터널)은 VM과 함께 지워지도록 app 모듈에 둔다.

# 삭제한 풀의 ID는 30일 동안 다시 쓸 수 없어, 완전 철거 뒤 바로 다시 만들 수 있게 접미사를 붙인다.
resource "random_id" "wif_suffix" {
  byte_length = 2
}

resource "google_iam_workload_identity_pool" "github" {
  workload_identity_pool_id = "${var.name}-gh-${random_id.wif_suffix.hex}"
  display_name              = "${var.name} GitHub Actions"

  depends_on = [google_project_service.required]
}

resource "google_iam_workload_identity_pool_provider" "github" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.github.workload_identity_pool_id
  workload_identity_pool_provider_id = "github"
  display_name                       = "GitHub Actions"

  attribute_mapping = {
    "google.subject"       = "assertion.sub"
    "attribute.repository" = "assertion.repository"
    "attribute.ref"        = "assertion.ref"
  }

  # 이 저장소의 배포 브랜치에서 실행한 워크플로만 토큰을 교환할 수 있다. fork나 다른 브랜치의 토큰은 거부된다.
  attribute_condition = "assertion.repository == '${var.github_repository}' && assertion.ref == 'refs/heads/${var.github_deploy_branch}'"

  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"
  }
}

resource "google_service_account" "deploy" {
  account_id   = "${var.name}-deploy"
  display_name = "${var.name} GitHub Actions deploy"

  depends_on = [google_project_service.required]
}

resource "google_service_account_iam_member" "deploy_workload_identity" {
  service_account_id = google_service_account.deploy.name
  role               = "roles/iam.workloadIdentityUser"
  member             = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.github.name}/attribute.repository/${var.github_repository}"
}

resource "google_artifact_registry_repository_iam_member" "deploy_push" {
  repository = google_artifact_registry_repository.app.repository_id
  location   = var.region
  role       = "roles/artifactregistry.writer"
  member     = google_service_account.deploy.member
}

# gcloud compute ssh가 VM과 프로젝트 메타데이터를 읽는 데 필요하다.
resource "google_project_iam_member" "deploy_compute_viewer" {
  project = var.project_id
  role    = "roles/compute.viewer"
  member  = google_service_account.deploy.member
}
