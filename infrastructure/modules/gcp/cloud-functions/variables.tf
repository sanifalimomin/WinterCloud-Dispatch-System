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

variable "memory_mb" {
  description = "Memory allocation in MB"
  type        = number
  default     = 512
}

variable "timeout_seconds" {
  description = "Function timeout in seconds"
  type        = number
  default     = 60
}

variable "max_instances" {
  type        = number
  default     = 10
}

variable "min_instances" {
  type        = number
  default     = 0
}

variable "pubsub_issues_topic" {
  type        = string
}

variable "firestore_database" {
  description = "Firestore database id (must match Cloud Run / app data)"
  type        = string
  default     = "(default)"
}

variable "dialogflow_location" {
  type        = string
  default     = "us-central1"
}

variable "dialogflow_agent_id" {
  description = "Dialogflow CX agent ID (for Sessions API)"
  type        = string
}

variable "issues_create_url" {
  type        = string
}

variable "wcds_api_key" {
  type        = string
  sensitive   = true
}
