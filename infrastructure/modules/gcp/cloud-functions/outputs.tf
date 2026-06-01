output "webhook_url" {
  description = "Dialogflow webhook URL"
  value       = try(google_cloudfunctions2_function.dialogflow_webhook.service_config[0].uri, null)
}

output "chatbot_proxy_url" {
  description = "Frontend chatbot proxy URL"
  value       = try(google_cloudfunctions2_function.chatbot_proxy.service_config[0].uri, null)
}

output "function_name" {
  description = "Cloud Function name"
  value       = google_cloudfunctions2_function.dialogflow_webhook.name
}

output "service_account_email" {
  description = "Service account email"
  value       = google_service_account.function_sa.email
}
