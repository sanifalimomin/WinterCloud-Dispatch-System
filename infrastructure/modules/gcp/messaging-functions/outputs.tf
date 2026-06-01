output "create_issue_ticket_url" {
  description = "fn_create_issue_ticket HTTP URL"
  value       = google_cloudfunctions2_function.create_issue_ticket.service_config[0].uri
}

output "get_issue_tickets_url" {
  description = "fn_get_issue_tickets HTTP URL"
  value       = google_cloudfunctions2_function.get_issue_tickets.service_config[0].uri
}

output "send_message_url" {
  description = "fn_send_message HTTP URL"
  value       = google_cloudfunctions2_function.send_message.service_config[0].uri
}

output "service_account_email" {
  description = "Issues service account email"
  value       = google_service_account.issues_sa.email
}
