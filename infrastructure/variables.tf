# GCP Variables
variable "gcp_project_id" {
  description = "GCP project ID"
  type        = string
}

variable "gcp_region" {
  description = "GCP region for resources"
  type        = string
  default     = "us-central1"
}

variable "gcp_credentials_path" {
  type        = string
  default     = ""
}

variable "environment" {
  description = "Environment name (dev, staging, prod)"
  type        = string
  validation {
    condition     = contains(["dev", "staging", "prod"], var.environment)
    error_message = "Environment must be dev, staging, or prod."
  }
}

variable "firestore_database_id" {
  description = "Firestore database ID"
  type        = string
}

variable "app_name" {
  description = "Application name"
  type        = string
  default     = "wcds"
}

variable "dialogflow_agent_name" {
  description = "Dialogflow CX agent display name"
  type        = string
}

variable "dialogflow_location" {
  description = "Dialogflow CX location/region (e.g., us-central1)"
  type        = string
  default     = "us-central1"
}

variable "chatbot_function_memory" {
  description = "Memory allocation for chatbot Cloud Function (MB)"
  type        = number
  default     = 512
}

variable "chatbot_function_timeout" {
  description = "Timeout for chatbot Cloud Function (seconds)"
  type        = number
  default     = 60
}

variable "frontend_cloud_run_service_name" {
  description = "Cloud Run service name for the frontend (empty skips creating the service)"
  type        = string
  default     = ""
}

variable "frontend_image_uri" {
  description = "Full Artifact Registry image URI for frontend Cloud Run. Empty uses region-docker.pkg.dev/PROJECT/wcds-frontend-ENV/wcds-frontend:ENV (same as deploy.sh)."
  type        = string
  default     = ""
}

# ── AWS Variables ──

variable "aws_region" {
  description = "AWS region for Lambda and DynamoDB"
  type        = string
  default     = "us-east-1"
}

variable "aws_profile" {
  description = "AWS named profile used by Terraform providers"
  type        = string
  default     = "wcds"
}

variable "ses_sender_email" {
  description = "SES verified From address (used by notification Lambdas and WCDS_Register welcome email). Set in terraform.tfvars to match a verified identity in SES."
  type        = string
  default     = ""
}

variable "wcds_api_key" {
  description = "Shared API key used between backend services"
  type        = string
  sensitive   = true
  default     = ""
}

