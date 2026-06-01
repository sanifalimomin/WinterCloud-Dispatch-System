module "gcp_firestore" {
  source = "./modules/gcp/firestore"

  project_id  = var.gcp_project_id
  region      = var.gcp_region
  environment = var.environment
  database_id = var.firestore_database_id
}

module "gcp_pubsub" {
  source = "./modules/gcp/pubsub"

  project_id  = var.gcp_project_id
  environment = var.environment
}

module "gcp_dialogflow" {
  source = "./modules/gcp/dialogflow"
  project_id         = var.gcp_project_id
  region             = var.gcp_region
  environment        = var.environment
  agent_display_name = var.dialogflow_agent_name
}

module "gcp_dialogflow_webhook" {
  source = "./modules/gcp/cloud-functions"
  project_id      = var.gcp_project_id
  region          = var.gcp_region
  environment     = var.environment
  memory_mb       = var.chatbot_function_memory
  timeout_seconds = var.chatbot_function_timeout
  max_instances   = 10
  min_instances   = 0
  firestore_database  = var.firestore_database_id
  pubsub_issues_topic = module.gcp_pubsub.issues_topic_name
  dialogflow_location = var.dialogflow_location
  dialogflow_agent_id = module.gcp_dialogflow.agent_id
  issues_create_url   = module.gcp_issues_functions.create_issue_ticket_url
  wcds_api_key        = var.wcds_api_key
}

module "gcp_issues_functions" {
  source = "./modules/gcp/messaging-functions"

  project_id               = var.gcp_project_id
  region                   = var.gcp_region
  environment              = var.environment
  issues_topic_name        = module.gcp_pubsub.issues_topic_name
  wcds_api_key             = var.wcds_api_key
  notification_trigger_url = module.aws_notifications.notification_trigger_url
}

module "gcp_serverless_backend" {
  source = "./modules/gcp/serverless-backend"

  project_id  = var.gcp_project_id
  region      = var.gcp_region
  environment = var.environment

  auth_api_url          = module.aws_auth.api_endpoint
  notifications_api_url = module.aws_notifications.api_endpoint
  issues_create_url     = module.gcp_issues_functions.create_issue_ticket_url
  issues_list_url       = module.gcp_issues_functions.get_issue_tickets_url
  issues_send_msg_url   = module.gcp_issues_functions.send_message_url
  analytics_api_url     = module.aws_analytics.api_endpoint
  firestore_database    = var.firestore_database_id
  wcds_api_key          = var.wcds_api_key
  chatbot_proxy_url     = module.gcp_dialogflow_webhook.chatbot_proxy_url
}

module "gcp_cloudrun_frontend" {
  count  = var.frontend_cloud_run_service_name != "" ? 1 : 0
  source = "./modules/gcp/cloudrun-frontend"

  project_id            = var.gcp_project_id
  region                = var.gcp_region
  environment           = var.environment
  service_name          = var.frontend_cloud_run_service_name
  image_uri             = var.frontend_image_uri
  container_port        = 80 # nginx in frontend/Dockerfile listens on 80 (not 8080 / Spring)
  firestore_database    = var.firestore_database_id
  auth_api_url          = module.aws_auth.api_endpoint
  notifications_api_url = module.aws_notifications.api_endpoint
  issues_create_url     = module.gcp_issues_functions.create_issue_ticket_url
  issues_list_url       = module.gcp_issues_functions.get_issue_tickets_url
  issues_send_msg_url   = module.gcp_issues_functions.send_message_url
  wcds_api_key          = var.wcds_api_key
  chatbot_proxy_url     = module.gcp_dialogflow_webhook.chatbot_proxy_url
}

module "aws_auth" {
  source = "./modules/aws/auth"

  aws_region       = var.aws_region
  environment      = var.environment
  ses_sender_email = var.ses_sender_email
}

module "aws_notifications" {
  source = "./modules/aws/notifications"

  aws_region       = var.aws_region
  environment      = var.environment
  wcds_api_key     = var.wcds_api_key
  ses_sender_email = var.ses_sender_email
}

module "aws_analytics" {
  source = "./modules/aws/analytics"

  aws_region                = var.aws_region
  environment               = var.environment
  wcds_api_key              = var.wcds_api_key
  notification_trigger_url  = module.aws_notifications.notification_trigger_url
}
