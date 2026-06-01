locals {
  name = "wcds-backend-${var.environment}"
}

resource "google_artifact_registry_repository" "backend" {
  project       = var.project_id
  location      = var.region
  repository_id = "wcds-backend"
  format        = "DOCKER"
  description   = "WCDS Spring Boot backend images"
}

resource "google_service_account" "cloudrun" {
  project      = var.project_id
  account_id   = "wcds-cloudrun-${var.environment}"
  display_name = "WCDS Cloud Run Backend (${var.environment})"
}

resource "google_project_iam_member" "cloudrun_firestore" {
  project = var.project_id
  role    = "roles/datastore.user"
  member  = "serviceAccount:${google_service_account.cloudrun.email}"
}

resource "google_project_iam_member" "cloudrun_pubsub" {
  project = var.project_id
  role    = "roles/pubsub.publisher"
  member  = "serviceAccount:${google_service_account.cloudrun.email}"
}

resource "google_project_iam_member" "cloudrun_ar_reader" {
  project = var.project_id
  role    = "roles/artifactregistry.reader"
  member  = "serviceAccount:${google_service_account.cloudrun.email}"
}

resource "google_cloud_run_v2_service" "backend" {
  project  = var.project_id
  name     = local.name
  location = var.region
  ingress  = "INGRESS_TRAFFIC_ALL"

  template {
    service_account = google_service_account.cloudrun.email

    scaling {
      min_instance_count = 0
      max_instance_count = 3
    }

    containers {
      image = var.image_uri != "" ? var.image_uri : "us-docker.pkg.dev/cloudrun/container/hello:latest"

      ports {
        container_port = var.container_port
      }

      resources {
        limits = {
          cpu    = "1"
          memory = "512Mi"
        }
        cpu_idle = true
      }

      env {
        name  = "GCP_PROJECT_ID"
        value = var.project_id
      }
      env {
        name  = "FIRESTORE_DATABASE"
        value = var.firestore_database
      }
      env {
        name  = "AUTH_API_URL"
        value = var.auth_api_url
      }
      env {
        name  = "NOTIFICATIONS_API_URL"
        value = var.notifications_api_url
      }
      env {
        name  = "ISSUES_CREATE_URL"
        value = var.issues_create_url
      }
      env {
        name  = "ISSUES_LIST_URL"
        value = var.issues_list_url
      }
      env {
        name  = "ISSUES_SEND_MSG_URL"
        value = var.issues_send_msg_url
      }
      env {
        name  = "WCDS_API_KEY"
        value = var.wcds_api_key
      }
      env {
        name  = "CHATBOT_PROXY_URL"
        value = var.chatbot_proxy_url
      }
    }
  }

  depends_on = [google_artifact_registry_repository.backend]
}

resource "google_cloud_run_v2_service_iam_member" "public_access" {
  project  = var.project_id
  location = var.region
  name     = google_cloud_run_v2_service.backend.name
  role     = "roles/run.invoker"
  member   = "allUsers"
}
