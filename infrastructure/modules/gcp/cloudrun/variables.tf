variable "image_uri" {
  description = "Full image URI to deploy. Leave empty to use placeholder on first deploy."
  type        = string
  default     = ""
}

variable "project_id" {
  description = "GCP project ID"
  type        = string
}

variable "region" {
  description = "GCP region"
  type        = string
  default     = "us-central1"
}

variable "environment" {
  description = "Environment name"
  type        = string
}

variable "container_port" {
  type        = number
  default     = 8080
}

variable "firestore_database" {
  description = "Firestore database ID"
  type        = string
  default     = "(default)"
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

variable "issues_get_url" {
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

variable "wcds_api_key" {
  type      = string
  sensitive = true
  default   = ""
}

variable "chatbot_proxy_url" {
  type    = string
  default = ""
}
