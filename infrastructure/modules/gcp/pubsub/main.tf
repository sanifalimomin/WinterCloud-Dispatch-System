resource "google_project_service" "pubsub" {
  project = var.project_id
  service = "pubsub.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_pubsub_topic" "issues" {
  name    = "wcds-issues-${var.environment}"
  project = var.project_id

  message_retention_duration = "86400s" # 24 hours

  depends_on = [google_project_service.pubsub]
}

resource "google_pubsub_subscription" "issues_forward" {
  name    = "wcds-issues-forward-${var.environment}"
  project = var.project_id
  topic   = google_pubsub_topic.issues.name

  ack_deadline_seconds = 60

  retry_policy {
    minimum_backoff = "10s"
    maximum_backoff = "600s"
  }

  dead_letter_policy {
    dead_letter_topic     = google_pubsub_topic.issues_dlq.id
    max_delivery_attempts = 5
  }
}

resource "google_pubsub_topic" "issues_dlq" {
  name    = "wcds-issues-dlq-${var.environment}"
  project = var.project_id
  
  message_retention_duration = "604800s" # 7 days
  
  depends_on = [google_project_service.pubsub]
}
