resource "google_project_service" "cloudfunctions" {
  project            = var.project_id
  service            = "cloudfunctions.googleapis.com"
  disable_on_destroy = false
}

resource "google_project_service" "cloudbuild" {
  project            = var.project_id
  service            = "cloudbuild.googleapis.com"
  disable_on_destroy = false
}

resource "google_project_service" "artifactregistry" {
  project            = var.project_id
  service            = "artifactregistry.googleapis.com"
  disable_on_destroy = false
}

resource "google_project_service" "run" {
  project            = var.project_id
  service            = "run.googleapis.com"
  disable_on_destroy = false
}

resource "google_service_account" "issues_sa" {
  account_id   = "wcds-issues-${var.environment}"
  display_name = "WCDS Issues Service Account"
  description  = "Service account for issue ticket Cloud Functions"
  project      = var.project_id
}

resource "google_project_iam_member" "issues_firestore" {
  project = var.project_id
  role    = "roles/datastore.user"
  member  = "serviceAccount:${google_service_account.issues_sa.email}"
}

resource "google_project_iam_member" "issues_pubsub_publisher" {
  project = var.project_id
  role    = "roles/pubsub.publisher"
  member  = "serviceAccount:${google_service_account.issues_sa.email}"
}

resource "google_project_iam_member" "issues_pubsub_subscriber" {
  project = var.project_id
  role    = "roles/pubsub.subscriber"
  member  = "serviceAccount:${google_service_account.issues_sa.email}"
}

resource "google_storage_bucket" "issues_bucket" {
  name                        = "${var.project_id}-${var.environment}-issues-src"
  location                    = var.region
  project                     = var.project_id
  uniform_bucket_level_access = true

  lifecycle_rule {
    condition { age = 30 }
    action    { type = "Delete" }
  }
}

data "archive_file" "create_issue_ticket_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_create_issue_ticket.zip"
  source_dir  = "${path.root}/../infrastructure/functions/issues/fn_create_issue_ticket"
}

resource "google_storage_bucket_object" "create_issue_ticket_src" {
  name   = "fn_create_issue_ticket-${data.archive_file.create_issue_ticket_zip.output_md5}.zip"
  bucket = google_storage_bucket.issues_bucket.name
  source = data.archive_file.create_issue_ticket_zip.output_path
}

resource "google_cloudfunctions2_function" "create_issue_ticket" {
  name        = "fn-create-issue-ticket-${var.environment}"
  location    = var.region
  description = "HTTP: publish issue to Pub/Sub for async ticket creation"
  project     = var.project_id

  build_config {
    runtime     = "python311"
    entry_point = "create_issue_ticket"
    source {
      storage_source {
        bucket = google_storage_bucket.issues_bucket.name
        object = google_storage_bucket_object.create_issue_ticket_src.name
      }
    }
  }

  service_config {
    max_instance_count    = 10
    min_instance_count    = 0
    available_memory      = "256M"
    timeout_seconds       = 60
    service_account_email = google_service_account.issues_sa.email
    environment_variables = {
      GCP_PROJECT_ID = var.project_id
      PUBSUB_TOPIC   = var.issues_topic_name
      WCDS_API_KEY   = var.wcds_api_key
    }
  }

  depends_on = [
    google_project_service.cloudfunctions,
    google_project_service.cloudbuild,
    google_project_service.artifactregistry,
    google_project_service.run,
  ]
}

resource "google_cloudfunctions2_function_iam_member" "create_issue_ticket_invoker" {
  project        = google_cloudfunctions2_function.create_issue_ticket.project
  location       = google_cloudfunctions2_function.create_issue_ticket.location
  cloud_function = google_cloudfunctions2_function.create_issue_ticket.name
  role           = "roles/cloudfunctions.invoker"
  member         = "allUsers"
}

resource "google_cloud_run_service_iam_member" "create_issue_ticket_run_invoker" {
  project  = google_cloudfunctions2_function.create_issue_ticket.project
  location = google_cloudfunctions2_function.create_issue_ticket.location
  service  = google_cloudfunctions2_function.create_issue_ticket.name
  role     = "roles/run.invoker"
  member   = "allUsers"
}

data "archive_file" "create_issue_ticket_receiver_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_create_issue_ticket_receiver.zip"
  source_dir  = "${path.root}/../infrastructure/functions/issues/fn_create_issue_ticket_receiver"
}

resource "google_storage_bucket_object" "create_issue_ticket_receiver_src" {
  name   = "fn_create_issue_ticket_receiver-${data.archive_file.create_issue_ticket_receiver_zip.output_md5}.zip"
  bucket = google_storage_bucket.issues_bucket.name
  source = data.archive_file.create_issue_ticket_receiver_zip.output_path
}

resource "google_cloudfunctions2_function" "create_issue_ticket_receiver" {
  name        = "fn-create-issue-ticket-receiver-${var.environment}"
  location    = var.region
  description = "Pub/Sub: save issue ticket to Firestore"
  project     = var.project_id

  build_config {
    runtime     = "python311"
    entry_point = "create_issue_ticket_receiver"
    source {
      storage_source {
        bucket = google_storage_bucket.issues_bucket.name
        object = google_storage_bucket_object.create_issue_ticket_receiver_src.name
      }
    }
  }

  service_config {
    max_instance_count    = 10
    min_instance_count    = 0
    available_memory      = "256M"
    timeout_seconds       = 60
    service_account_email = google_service_account.issues_sa.email
    environment_variables = {
      GCP_PROJECT_ID           = var.project_id
      WCDS_API_KEY             = var.wcds_api_key
      NOTIFICATION_TRIGGER_URL = var.notification_trigger_url
    }
  }

  event_trigger {
    trigger_region = var.region
    event_type     = "google.cloud.pubsub.topic.v1.messagePublished"
    pubsub_topic   = "projects/${var.project_id}/topics/${var.issues_topic_name}"
    retry_policy   = "RETRY_POLICY_RETRY"
  }

  depends_on = [
    google_project_service.cloudfunctions,
    google_project_service.cloudbuild,
    google_project_service.artifactregistry,
    google_project_service.run,
  ]
}

data "archive_file" "get_issue_tickets_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_get_issue_tickets.zip"
  source_dir  = "${path.root}/../infrastructure/functions/issues/fn_get_issue_tickets"
}

resource "google_storage_bucket_object" "get_issue_tickets_src" {
  name   = "fn_get_issue_tickets-${data.archive_file.get_issue_tickets_zip.output_md5}.zip"
  bucket = google_storage_bucket.issues_bucket.name
  source = data.archive_file.get_issue_tickets_zip.output_path
}

resource "google_cloudfunctions2_function" "get_issue_tickets" {
  name        = "fn-get-issue-tickets-${var.environment}"
  location    = var.region
  description = "HTTP GET: list all issue tickets for a user"
  project     = var.project_id

  build_config {
    runtime     = "python311"
    entry_point = "get_issue_tickets"
    source {
      storage_source {
        bucket = google_storage_bucket.issues_bucket.name
        object = google_storage_bucket_object.get_issue_tickets_src.name
      }
    }
  }

  service_config {
    max_instance_count    = 10
    min_instance_count    = 0
    available_memory      = "256M"
    timeout_seconds       = 60
    service_account_email = google_service_account.issues_sa.email
    environment_variables = {
      GCP_PROJECT_ID = var.project_id
      WCDS_API_KEY   = var.wcds_api_key
    }
  }

  depends_on = [
    google_project_service.cloudfunctions,
    google_project_service.cloudbuild,
    google_project_service.artifactregistry,
    google_project_service.run,
  ]
}

resource "google_cloudfunctions2_function_iam_member" "get_issue_tickets_invoker" {
  project        = google_cloudfunctions2_function.get_issue_tickets.project
  location       = google_cloudfunctions2_function.get_issue_tickets.location
  cloud_function = google_cloudfunctions2_function.get_issue_tickets.name
  role           = "roles/cloudfunctions.invoker"
  member         = "allUsers"
}

resource "google_cloud_run_service_iam_member" "get_issue_tickets_run_invoker" {
  project  = google_cloudfunctions2_function.get_issue_tickets.project
  location = google_cloudfunctions2_function.get_issue_tickets.location
  service  = google_cloudfunctions2_function.get_issue_tickets.name
  role     = "roles/run.invoker"
  member   = "allUsers"
}

data "archive_file" "send_message_zip" {
  type        = "zip"
  output_path = "${path.module}/fn_send_message.zip"
  source_dir  = "${path.root}/../infrastructure/functions/issues/fn_send_message"
}

resource "google_storage_bucket_object" "send_message_src" {
  name   = "fn_send_message-${data.archive_file.send_message_zip.output_md5}.zip"
  bucket = google_storage_bucket.issues_bucket.name
  source = data.archive_file.send_message_zip.output_path
}

resource "google_cloudfunctions2_function" "send_message" {
  name        = "fn-send-message-${var.environment}"
  location    = var.region
  description = "HTTP POST: send a message in an issue ticket"
  project     = var.project_id

  build_config {
    runtime     = "python311"
    entry_point = "send_message"
    source {
      storage_source {
        bucket = google_storage_bucket.issues_bucket.name
        object = google_storage_bucket_object.send_message_src.name
      }
    }
  }

  service_config {
    max_instance_count    = 10
    min_instance_count    = 0
    available_memory      = "256M"
    timeout_seconds       = 60
    service_account_email = google_service_account.issues_sa.email
    environment_variables = {
      GCP_PROJECT_ID           = var.project_id
      WCDS_API_KEY             = var.wcds_api_key
      NOTIFICATION_TRIGGER_URL = var.notification_trigger_url
    }
  }

  depends_on = [
    google_project_service.cloudfunctions,
    google_project_service.cloudbuild,
    google_project_service.artifactregistry,
    google_project_service.run,
  ]
}

resource "google_cloudfunctions2_function_iam_member" "send_message_invoker" {
  project        = google_cloudfunctions2_function.send_message.project
  location       = google_cloudfunctions2_function.send_message.location
  cloud_function = google_cloudfunctions2_function.send_message.name
  role           = "roles/cloudfunctions.invoker"
  member         = "allUsers"
}

resource "google_cloud_run_service_iam_member" "send_message_run_invoker" {
  project  = google_cloudfunctions2_function.send_message.project
  location = google_cloudfunctions2_function.send_message.location
  service  = google_cloudfunctions2_function.send_message.name
  role     = "roles/run.invoker"
  member   = "allUsers"
}
