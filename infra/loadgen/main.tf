# k6 부하 생성기는 테스트할 때만 만들고 바로 지운다. 앱과 CPU를 나눠 쓰지 않게 별도 VM에서 실행한다.
terraform {
  required_version = ">= 1.11"

  backend "gcs" {
    prefix = "loadgen"
  }

  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 7.0"
    }
  }
}

provider "google" {
  project = var.project_id
  region  = var.region
  zone    = var.zone
}

data "terraform_remote_state" "persistent" {
  backend = "gcs"

  config = {
    bucket = "${var.project_id}-tfstate"
    prefix = "persistent"
  }
}

locals {
  # k6-run이 읽는 비밀값이다. JWT_SECRET은 모임장 토큰을 서명하고, GOOGLE_CLIENT_ID는 테스트 ID 토큰의 aud다.
  # 나머지 셋은 호스트 지표와 k6 결과를 Grafana Cloud로 보낸다. 이 VM은 테스트가 끝나면 지운다.
  k6_secrets = [
    "JWT_SECRET",
    "GOOGLE_CLIENT_ID",
    "GRAFANA_CLOUD_METRICS_URL",
    "GRAFANA_CLOUD_METRICS_USERNAME",
    "GRAFANA_CLOUD_API_TOKEN",
  ]
}

resource "google_service_account" "k6" {
  account_id   = "${var.name}-k6"
  display_name = "${var.name} k6 VM"
}

resource "google_secret_manager_secret_iam_member" "k6_read" {
  for_each = toset(local.k6_secrets)

  secret_id = each.value
  role      = "roles/secretmanager.secretAccessor"
  member    = google_service_account.k6.member
}

# 앱이 구글 ID 토큰을 검증하려고 이 VM의 테스트 JWKS를 읽는다. 앱 VM(web 태그)에서 오는 요청만 받는다.
resource "google_compute_firewall" "jwks" {
  name    = "${var.name}-loadgen-jwks"
  network = data.terraform_remote_state.persistent.outputs.network_id

  source_tags = ["web"]
  target_tags = ["loadgen"]

  allow {
    protocol = "tcp"
    ports    = ["8000"]
  }
}

resource "google_compute_instance" "k6" {
  name         = "${var.name}-k6"
  machine_type = var.machine_type
  tags         = ["ssh-from-iap", "loadgen"]

  boot_disk {
    auto_delete = true

    initialize_params {
      image = "projects/ubuntu-os-cloud/global/images/family/ubuntu-2404-lts-amd64"
      size  = 20
      type  = "pd-balanced"
    }
  }

  network_interface {
    subnetwork = data.terraform_remote_state.persistent.outputs.subnet_id

    # 패키지 설치에 인터넷이 필요하다. 들어오는 연결은 IAP SSH만 방화벽이 허용한다.
    access_config {}
  }

  service_account {
    email  = google_service_account.k6.email
    scopes = ["cloud-platform"]
  }

  # 시작 스크립트가 메타데이터 서버에서 읽어 VM에 설치하는 파일들이다.
  metadata = {
    enable-oslogin = "TRUE"
    test-jwks      = file("${path.module}/../../k6/test-jwks.sh")
    alloy-config   = file("${path.module}/alloy.alloy")
    k6-run         = file("${path.module}/k6-run.sh")
  }

  metadata_startup_script = file("${path.module}/startup.sh")

  depends_on = [google_secret_manager_secret_iam_member.k6_read]
}
