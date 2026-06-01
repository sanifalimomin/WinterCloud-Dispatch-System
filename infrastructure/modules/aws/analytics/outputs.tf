output "api_endpoint" {
  description = "Analytics API Gateway base URL"
  value       = aws_apigatewayv2_api.analytics_api.api_endpoint
}

output "submit_feedback_url" {
  description = "URL for submitting feedback (POST)"
  value       = "${aws_apigatewayv2_api.analytics_api.api_endpoint}/feedback"
}

output "get_feedback_url" {
  description = "URL for retrieving feedback (GET)"
  value       = "${aws_apigatewayv2_api.analytics_api.api_endpoint}/feedback"
}

output "get_statistics_url" {
  description = "URL for retrieving analytics statistics (GET)"
  value       = "${aws_apigatewayv2_api.analytics_api.api_endpoint}/statistics"
}

output "feedback_table_name" {
  description = "DynamoDB table used for feedback records"
  value       = aws_dynamodb_table.feedback.name
}

output "user_stats_table_name" {
  description = "DynamoDB table used for user statistics"
  value       = aws_dynamodb_table.user_stats.name
}
