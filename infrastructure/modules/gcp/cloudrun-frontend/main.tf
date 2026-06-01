locals {
  image = var.image_uri != "" ? var.image_uri : "${var.region}-docker.pkg.dev/${var.project_id}/wcds-frontend-${var.environment}/wcds-frontend:${var.environment}"
}

resource "google_project_service" "required" {
  for_each = toset([
    "run.googleapis.com",
    "artifactregistry.googleapis.com",
  ])
  project            = var.project_id
  service            = each.value
  disable_on_destroy = false
}

data "google_artifact_registry_repository" "frontend" {
  project       = var.project_id
  location      = var.region
  repository_id = "wcds-frontend-${var.environment}"

  depends_on = [google_project_service.required]
}

resource "google_service_account" "cloudrun" {
  project      = var.project_id
  account_id   = "wcds-cr-fe-${var.environment}"
  display_name = "WCDS Cloud Run Frontend (${var.environment})"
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

resource "google_cloud_run_v2_service" "frontend" {
  project  = var.project_id
  name     = var.service_name
  location = var.region
  ingress  = "INGRESS_TRAFFIC_ALL"

  template {
    service_account = google_service_account.cloudrun.email

    scaling {
      min_instance_count = 0
      max_instance_count = 5
    }

    containers {
      image = local.image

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

  depends_on = [
    data.google_artifact_registry_repository.frontend,
    google_project_service.required,
  ]
}

resource "google_cloud_run_v2_service_iam_member" "public_access" {
  project  = var.project_id
  location = var.region
  name     = google_cloud_run_v2_service.frontend.name
  role     = "roles/run.invoker"
  member   = "allUsers"
}
