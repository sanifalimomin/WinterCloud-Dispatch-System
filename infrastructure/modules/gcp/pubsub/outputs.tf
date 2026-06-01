output "issues_topic_name" {
  description = "Issues topic name"
  value       = google_pubsub_topic.issues.name
}

output "issues_topic_id" {
  description = "Issues topic ID"
  value       = google_pubsub_topic.issues.id
}

output "issues_subscription_name" {
  description = "Issues subscription name"
  value       = google_pubsub_subscription.issues_forward.name
}

