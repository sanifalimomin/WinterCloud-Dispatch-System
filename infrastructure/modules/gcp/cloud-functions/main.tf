resource "google_project_service" "cloudfunctions" {
  project = var.project_id
  service = "cloudfunctions.googleapis.com"  
  disable_on_destroy = false
}

resource "google_project_service" "cloudbuild" {
  project = var.project_id
  service = "cloudbuild.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_project_service" "artifactregistry" {
  project = var.project_id
  service = "artifactregistry.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_project_service" "run" {
  project = var.project_id
  service = "run.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_project_service" "secretmanager" {
  project = var.project_id
  service = "secretmanager.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_storage_bucket" "function_bucket" {
  name     = "${var.project_id}-${var.environment}-functions"
  location = var.region
  project  = var.project_id
  
  uniform_bucket_level_access = true
  
  lifecycle_rule {
    condition {
      age = 30
    }
    action {
      type = "Delete"
    }
  }
  
  depends_on = [google_project_service.cloudfunctions]
}

resource "null_resource" "build_function" {
  triggers = {
    source_hash = md5(join("", concat(
      [
        filemd5("${path.root}/../backend/build.gradle")
      ],
      [
        for f in fileset("${path.root}/../backend/src", "**/*.java") :
        filemd5("${path.root}/../backend/src/${f}")
      ]
    )))
  }

  provisioner "local-exec" {
    command = <<EOT
      cd ${path.root}/../backend
      ./gradlew shadowJar
    EOT
  }
}

data "archive_file" "function_zip" {
  type        = "zip"
  output_path = "${path.module}/webhook-function.zip"
  source_file = "${path.root}/../backend/build/libs/wcds-all-1.0.0-SNAPSHOT-all.jar"
  
  depends_on = [null_resource.build_function]
}

resource "google_storage_bucket_object" "function_zip" {
  name   = "dialogflow-webhook-${var.environment}-${timestamp()}.zip"
  bucket = google_storage_bucket.function_bucket.name
  source = data.archive_file.function_zip.output_path

  depends_on = [data.archive_file.function_zip]
}

resource "google_cloudfunctions2_function" "dialogflow_webhook" {
  name        = "dialogflow-webhook-${var.environment}"
  location    = var.region
  description = "Dialogflow CX webhook handler for WCDS Virtual Assistant"

  build_config {
    runtime     = "java21"
    entry_point = "com.wintersoft.wcds.chatbot.DialogflowWebhook"
    
    source {
      storage_source {
        bucket = google_storage_bucket.function_bucket.name
        object = google_storage_bucket_object.function_zip.name
      }
    }
  }

  service_config {
    max_instance_count = var.max_instances
    min_instance_count = var.min_instances
    available_memory   = "${var.memory_mb}M"
    timeout_seconds    = var.timeout_seconds
    
    environment_variables = {
      GCP_PROJECT_ID        = var.project_id
      FIRESTORE_DATABASE    = var.firestore_database
      PUBSUB_ISSUES_TOPIC   = var.pubsub_issues_topic
    }
    
    service_account_email = google_service_account.function_sa.email
  }

  depends_on = [
    google_project_service.cloudfunctions,
    google_project_service.cloudbuild,
    google_project_service.artifactregistry,
    google_project_service.run
  ]
}

resource "google_cloudfunctions2_function" "chatbot_proxy" {
  name        = "chatbot-proxy-${var.environment}"
  location    = var.region
  description = "Frontend proxy for Dialogflow CX (WCDS Virtual Assistant)"

  build_config {
    runtime     = "java21"
    entry_point = "com.wintersoft.wcds.chatbot.ChatbotProxy"

    source {
      storage_source {
        bucket = google_storage_bucket.function_bucket.name
        object = google_storage_bucket_object.function_zip.name
      }
    }
  }

  service_config {
    max_instance_count = 5
    min_instance_count = 0
    available_memory   = "${var.memory_mb}M"
    timeout_seconds    = var.timeout_seconds

    environment_variables = {
      GCP_PROJECT_ID        = var.project_id
      DIALOGFLOW_LOCATION   = var.dialogflow_location
      DIALOGFLOW_AGENT_ID   = var.dialogflow_agent_id
      ISSUES_CREATE_URL     = var.issues_create_url
      WCDS_API_KEY          = var.wcds_api_key
    }

    service_account_email = google_service_account.function_sa.email
  }

  depends_on = [
    google_project_service.cloudfunctions,
    google_project_service.cloudbuild,
    google_project_service.artifactregistry,
    google_project_service.run
  ]
}

resource "google_service_account" "function_sa" {
  account_id   = "dialogflow-webhook-${var.environment}"
  display_name = "Dialogflow Webhook Service Account"
  description  = "Service account for Dialogflow CX webhook Cloud Function"
}

resource "google_project_iam_member" "function_firestore" {
  project = var.project_id
  role    = "roles/datastore.user"
  member  = "serviceAccount:${google_service_account.function_sa.email}"
}

resource "google_project_iam_member" "function_pubsub" {
  project = var.project_id
  role    = "roles/pubsub.publisher"
  member  = "serviceAccount:${google_service_account.function_sa.email}"
}

resource "google_project_iam_member" "function_secrets" {
  project = var.project_id
  role    = "roles/secretmanager.secretAccessor"
  member  = "serviceAccount:${google_service_account.function_sa.email}"
}

resource "google_project_iam_member" "function_dialogflow" {
  project = var.project_id
  role    = "roles/dialogflow.client"
  member  = "serviceAccount:${google_service_account.function_sa.email}"
}

resource "google_cloudfunctions2_function_iam_member" "invoker" {
  project        = google_cloudfunctions2_function.dialogflow_webhook.project
  location       = google_cloudfunctions2_function.dialogflow_webhook.location
  cloud_function = google_cloudfunctions2_function.dialogflow_webhook.name
  role           = "roles/cloudfunctions.invoker"
  member         = "allUsers"
}

resource "google_cloudfunctions2_function_iam_member" "chatbot_proxy_invoker" {
  project        = google_cloudfunctions2_function.chatbot_proxy.project
  location       = google_cloudfunctions2_function.chatbot_proxy.location
  cloud_function = google_cloudfunctions2_function.chatbot_proxy.name
  role           = "roles/cloudfunctions.invoker"
  member         = "allUsers"
}