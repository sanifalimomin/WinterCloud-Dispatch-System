output "api_endpoint" {
  description = "Notifications API Gateway base URL"
  value       = aws_apigatewayv2_api.notifications_api.api_endpoint
}

output "notification_trigger_url" {
  description = "URL to trigger a notification (POST)"
  value       = "${aws_apigatewayv2_api.notifications_api.api_endpoint}/notifications/trigger"
}

output "get_notifications_url" {
  description = "URL to get user notifications (GET)"
  value       = "${aws_apigatewayv2_api.notifications_api.api_endpoint}/notifications"
}

output "sns_topic_arn" {
  description = "SNS topic ARN for notifications"
  value       = aws_sns_topic.notifications.arn
}

output "dynamodb_table_name" {
  description = "DynamoDB notifications table name"
  value       = aws_dynamodb_table.notifications.name
}
