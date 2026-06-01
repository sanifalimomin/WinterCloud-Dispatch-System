variable "project_id" {
  type = string
}

variable "region" {
  type = string
}

variable "environment" {
  type = string
}

variable "firestore_database" {
  type    = string
  default = "(default)"
}

variable "auth_api_url" {
  type = string
}

variable "notifications_api_url" {
  type = string
}

variable "issues_create_url" {
  type = string
}

variable "issues_list_url" {
  type = string
}

variable "issues_send_msg_url" {
  type = string
}

variable "chatbot_proxy_url" {
  type = string
}

variable "analytics_api_url" {
  type = string
}

variable "wcds_api_key" {
  type      = string
  sensitive = true
}
