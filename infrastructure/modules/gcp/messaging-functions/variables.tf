variable "project_id" {
  description = "GCP project ID"
  type        = string
}

variable "region" {
  description = "GCP region"
  type        = string
}

variable "environment" {
  description = "Environment name"
  type        = string
}

variable "issues_topic_name" {
  description = "Pub/Sub issues topic name"
  type        = string
}

variable "wcds_api_key" {
  description = "Shared API key for inter-service authentication"
  type        = string
  sensitive   = true
}

variable "notification_trigger_url" {
  description = "AWS Lambda notification trigger URL"
  type        = string
  default     = ""
}
