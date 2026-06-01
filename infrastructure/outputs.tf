output "dialogflow_webhook_url" {
  description = "Dialogflow CX webhook URL (configure in Agent → Webhooks)"
  value       = module.gcp_dialogflow_webhook.webhook_url
}

output "chatbot_proxy_url" {
  description = "ChatbotProxy Cloud Function URL (Cloud Run sets CHATBOT_PROXY_URL to this)"
  value       = module.gcp_dialogflow_webhook.chatbot_proxy_url
}

output "dialogflow_agent_id" {
  description = "Dialogflow CX agent ID"
  value       = module.gcp_dialogflow.agent_id
}

output "firestore_database" {
  description = "Firestore database name"
  value       = module.gcp_firestore.database_name
}

output "pubsub_topics" {
  description = "Pub/Sub topic names"
  value = {
    issues = module.gcp_pubsub.issues_topic_name
  }
}

output "issues_function_urls" {
  description = "Issue ticket Cloud Function URLs"
  value = {
    create_issue_ticket = module.gcp_issues_functions.create_issue_ticket_url
    get_issue_tickets   = module.gcp_issues_functions.get_issue_tickets_url
    send_message        = module.gcp_issues_functions.send_message_url
  }
}

output "notifications_api_endpoint" {
  description = "AWS Notifications API Gateway endpoint"
  value       = module.aws_notifications.api_endpoint
}

output "notification_trigger_url" {
  description = "Internal URL for triggering notifications"
  value       = module.aws_notifications.notification_trigger_url
}

output "auth_api_endpoint" {
  description = "AWS Auth API Gateway endpoint"
  value       = module.aws_auth.api_endpoint
}

output "analytics_api_endpoint" {
  description = "AWS Analytics API Gateway endpoint"
  value       = module.aws_analytics.api_endpoint
}

output "analytics_urls" {
  description = "Analytics API URLs"
  value = {
    submit_feedback = module.aws_analytics.submit_feedback_url
    get_feedback    = module.aws_analytics.get_feedback_url
    get_statistics  = module.aws_analytics.get_statistics_url
  }
}

output "auth_urls" {
  description = "All Auth API URLs"
  value = {
    register         = module.aws_auth.register_url
    login            = module.aws_auth.login_url
    security_check   = module.aws_auth.security_check_url

  }
}

output "cognito_user_pool_id" {
  description = "Cognito User Pool ID"
  value       = module.aws_auth.cognito_user_pool_id
}

output "cognito_client_id" {
  description = "Cognito App Client ID"
  value       = module.aws_auth.cognito_client_id
}

output "deployment_info" {
  description = "Deployment information"
  value = {
    environment = var.environment
    gcp_region  = var.gcp_region
    aws_region  = var.aws_region
    app_name    = var.app_name
    modules     = "Module 1 (Auth), Module 2 (Chatbot), Module 3 (Issues), Module 4 (Notifications), Module 5 (Analytics)"
  }
}

output "backend_url" {
  description = "Public HTTPS URL of the WCDS backend (API Gateway)"
  value       = module.gcp_serverless_backend.gateway_url
}


output "frontend_url" {
  description = "Public HTTPS URL of the WCDS frontend (Cloud Run — nginx static SPA from frontend/Dockerfile)"
  value       = length(module.gcp_cloudrun_frontend) > 0 ? module.gcp_cloudrun_frontend[0].frontend_url : null
}

output "frontend_image_uri" {
  description = "Container image URI used by frontend Cloud Run"
  value       = length(module.gcp_cloudrun_frontend) > 0 ? module.gcp_cloudrun_frontend[0].image_uri : null
}
