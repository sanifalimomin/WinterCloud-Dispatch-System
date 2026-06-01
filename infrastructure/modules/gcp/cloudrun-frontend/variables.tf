variable "project_id" {
  description = "GCP project ID"
  type        = string
}

variable "region" {
  description = "GCP region"
  type        = string
}

variable "environment" {
  description = "Environment name (dev, staging, prod)"
  type        = string
}

variable "service_name" {
  description = "Cloud Run service name (e.g. wcds-frontend-dev)"
  type        = string
}

variable "image_uri" {
  type        = string
  default     = ""
}

variable "container_port" {
  type        = number
  default     = 80
}

variable "firestore_database" {
  description = "Firestore database ID"
  type        = string
}

variable "auth_api_url" {
  type    = string
  default = ""
}

variable "notifications_api_url" {
  type    = string
  default = ""
}

variable "issues_create_url" {
  type    = string
  default = ""
}

variable "issues_list_url" {
  type    = string
  default = ""
}

variable "issues_send_msg_url" {
  type    = string
  default = ""
}

variable "chatbot_proxy_url" {
  type    = string
  default = ""
}

variable "wcds_api_key" {
  type      = string
  sensitive = true
  default   = ""
}
