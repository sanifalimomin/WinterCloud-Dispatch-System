resource "google_project_service" "required" {
  for_each = toset([
    "cloudfunctions.googleapis.com",
    "cloudbuild.googleapis.com",
    "artifactregistry.googleapis.com",
    "run.googleapis.com",
    "apigateway.googleapis.com"
  ])
  project            = var.project_id
  service            = each.value
  disable_on_destroy = false
}

locals {
  endpoints = {
    auth_register                      = { method = "post", path = "/api/auth/register", entry_point = "com.wintersoft.wcds.functions.AuthRegisterFunction" }
    auth_login                         = { method = "post", path = "/api/auth/login", entry_point = "com.wintersoft.wcds.functions.AuthLoginFunction" }
    auth_security_check                = { method = "post", path = "/api/auth/security_check", entry_point = "com.wintersoft.wcds.functions.AuthSecurityCheckFunction" }
    auth_me                            = { method = "get", path = "/api/auth/me", entry_point = "com.wintersoft.wcds.functions.AuthMeFunction" }
    auth_logout                        = { method = "post", path = "/api/auth/logout", entry_point = "com.wintersoft.wcds.functions.AuthLogoutFunction" }
    users_get                          = { method = "get", path = "/api/users/{userId}", entry_point = "com.wintersoft.wcds.functions.UsersGetFunction" }
    users_patch                        = { method = "patch", path = "/api/users/{userId}", entry_point = "com.wintersoft.wcds.functions.UsersPatchFunction" }
    services_get                       = { method = "get", path = "/api/services", entry_point = "com.wintersoft.wcds.functions.ServicesGetFunction" }
    services_post                      = { method = "post", path = "/api/services", entry_point = "com.wintersoft.wcds.functions.ServicesPostFunction" }
    services_code_get                  = { method = "get", path = "/api/services/{code}", entry_point = "com.wintersoft.wcds.functions.ServicesCodeGetFunction" }
    services_code_patch                = { method = "patch", path = "/api/services/{code}", entry_point = "com.wintersoft.wcds.functions.ServicesCodePatchFunction" }
    services_code_delete               = { method = "delete", path = "/api/services/{code}", entry_point = "com.wintersoft.wcds.functions.ServicesCodeDeleteFunction" }
    services_owners_post               = { method = "post", path = "/api/services/{code}/owners", entry_point = "com.wintersoft.wcds.functions.ServicesOwnersPostFunction" }
    services_owners_operator_delete    = { method = "delete", path = "/api/services/{code}/owners/{operatorId}", entry_point = "com.wintersoft.wcds.functions.ServicesOwnersOperatorDeleteFunction" }
    services_discount_codes_post       = { method = "post", path = "/api/services/{code}/discount-codes", entry_point = "com.wintersoft.wcds.functions.ServicesDiscountCodesPostFunction" }
    services_discount_codes_get        = { method = "get", path = "/api/services/{code}/discount-codes", entry_point = "com.wintersoft.wcds.functions.ServicesDiscountCodesGetFunction" }
    services_discount_codes_dc_delete  = { method = "delete", path = "/api/services/{code}/discount-codes/{dcCode}", entry_point = "com.wintersoft.wcds.functions.ServicesDiscountCodesDcDeleteFunction" }
    bookings_post                      = { method = "post", path = "/api/bookings", entry_point = "com.wintersoft.wcds.functions.BookingsPostFunction" }
    bookings_get                       = { method = "get", path = "/api/bookings", entry_point = "com.wintersoft.wcds.functions.BookingsGetFunction" }
    bookings_code_get                  = { method = "get", path = "/api/bookings/{code}", entry_point = "com.wintersoft.wcds.functions.BookingsCodeGetFunction" }
    bookings_code_delete               = { method = "delete", path = "/api/bookings/{code}", entry_point = "com.wintersoft.wcds.functions.BookingsCodeDeleteFunction" }
    bookings_accept_patch              = { method = "patch", path = "/api/bookings/{code}/accept", entry_point = "com.wintersoft.wcds.functions.BookingsAcceptPatchFunction" }
    bookings_reject_patch              = { method = "patch", path = "/api/bookings/{code}/reject", entry_point = "com.wintersoft.wcds.functions.BookingsRejectPatchFunction" }
    bookings_status_patch              = { method = "patch", path = "/api/bookings/{code}/status", entry_point = "com.wintersoft.wcds.functions.BookingsStatusPatchFunction" }
    feedback_post                      = { method = "post", path = "/api/feedback", entry_point = "com.wintersoft.wcds.functions.FeedbackPostFunction" }
    feedback_get                       = { method = "get", path = "/api/feedback", entry_point = "com.wintersoft.wcds.functions.FeedbackGetFunction" }
    stats_get                          = { method = "get", path = "/api/stats", entry_point = "com.wintersoft.wcds.functions.StatsGetFunction" }
    discount_codes_validate_post       = { method = "post", path = "/api/discount-codes/validate", entry_point = "com.wintersoft.wcds.functions.DiscountCodesValidatePostFunction" }
    notifications_get                  = { method = "get", path = "/api/notifications", entry_point = "com.wintersoft.wcds.functions.NotificationsGetFunction" }
    notifications_read_patch           = { method = "patch", path = "/api/notifications/{id}/read", entry_point = "com.wintersoft.wcds.functions.NotificationsReadPatchFunction" }
    create_issue_ticket_post           = { method = "post", path = "/api/create-issue-ticket", entry_point = "com.wintersoft.wcds.functions.CreateIssueTicketPostFunction" }
    issue_tickets_get                  = { method = "get", path = "/api/issue-tickets", entry_point = "com.wintersoft.wcds.functions.IssueTicketsGetFunction" }
    send_message_post                  = { method = "post", path = "/api/send-message", entry_point = "com.wintersoft.wcds.functions.SendMessagePostFunction" }
    chatbot_message_post               = { method = "post", path = "/api/chatbot/message", entry_point = "com.wintersoft.wcds.functions.ChatbotMessagePostFunction" }
  }
}

resource "google_storage_bucket" "function_bucket" {
  name                        = "${var.project_id}-${var.environment}-serverless-backend"
  location                    = var.region
  project                     = var.project_id
  uniform_bucket_level_access = true
}

resource "null_resource" "build_function" {
  triggers = {
    source_hash = md5(join("", concat(
      [filemd5("${path.root}/../backend/build.gradle")],
      [for f in fileset("${path.root}/../backend/src", "**/*.java") : filemd5("${path.root}/../backend/src/${f}")]
    )))
  }

  provisioner "local-exec" {
    working_dir = abspath("${path.module}/../../../../backend")
    command     = "gradlew.bat shadowJar"
    interpreter = ["cmd", "/C"]
  }
}

data "archive_file" "function_zip" {
  type        = "zip"
  output_path = "${path.module}/wcds-api-function.zip"
  source_file = "${path.root}/../backend/build/libs/wcds-all-1.0.0-SNAPSHOT-all.jar"
  depends_on  = [null_resource.build_function]
}

resource "google_storage_bucket_object" "function_zip" {
  name   = "wcds-api-function-${var.environment}-${timestamp()}.zip"
  bucket = google_storage_bucket.function_bucket.name
  source = data.archive_file.function_zip.output_path
}

resource "google_service_account" "function_sa" {
  account_id   = "wcds-api-fn-${var.environment}"
  display_name = "WCDS API Function (${var.environment})"
}

resource "google_project_iam_member" "function_firestore" {
  project = var.project_id
  role    = "roles/datastore.user"
  member  = "serviceAccount:${google_service_account.function_sa.email}"
}

resource "google_cloudfunctions2_function" "wcds_api" {
  for_each = local.endpoints
  name     = "wcds-${replace(each.key, "_", "-")}-${var.environment}"
  location = var.region

  build_config {
    runtime     = "java21"
    entry_point = each.value.entry_point
    source {
      storage_source {
        bucket = google_storage_bucket.function_bucket.name
        object = google_storage_bucket_object.function_zip.name
      }
    }
  }

  service_config {
    available_memory      = "1024M"
    timeout_seconds       = 120
    max_instance_count    = 10
    min_instance_count    = 0
    service_account_email = google_service_account.function_sa.email
    environment_variables = {
      GCP_PROJECT_ID        = var.project_id
      FIRESTORE_DATABASE    = var.firestore_database
      AUTH_API_URL          = var.auth_api_url
      NOTIFICATIONS_API_URL = var.notifications_api_url
      ISSUES_CREATE_URL     = var.issues_create_url
      ISSUES_LIST_URL       = var.issues_list_url
      ISSUES_SEND_MSG_URL   = var.issues_send_msg_url
      CHATBOT_PROXY_URL     = var.chatbot_proxy_url
      ANALYTICS_API_URL     = var.analytics_api_url
      WCDS_API_KEY          = var.wcds_api_key
    }
  }

  depends_on = [google_project_service.required]
}

resource "google_cloudfunctions2_function_iam_member" "invoker" {
  for_each       = google_cloudfunctions2_function.wcds_api
  project        = each.value.project
  location       = each.value.location
  cloud_function = each.value.name
  role           = "roles/cloudfunctions.invoker"
  member         = "allUsers"
}

resource "google_api_gateway_api" "api" {
  provider = google-beta
  api_id   = "wcds-api-${var.environment}"
}

resource "google_api_gateway_api_config" "api_config" {
  provider      = google-beta
  api           = google_api_gateway_api.api.api_id
  api_config_id_prefix = "wcds-api-config-${var.environment}-"

  openapi_documents {
    document {
      path     = "openapi.yaml"
      contents = base64encode(templatefile("${path.module}/openapi.yaml.tftpl", {
        endpoint_urls = { for k, fn in google_cloudfunctions2_function.wcds_api : k => fn.service_config[0].uri }
      }))
    }
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "google_api_gateway_gateway" "gateway" {
  provider   = google-beta
  gateway_id = "wcds-gateway-${var.environment}"
  api_config = google_api_gateway_api_config.api_config.id
  region     = var.region
}
