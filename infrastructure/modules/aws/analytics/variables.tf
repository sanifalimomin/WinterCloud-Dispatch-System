variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "environment" {
  type = string
}

variable "wcds_api_key" {
  type      = string
  sensitive = true
}

variable "notification_trigger_url" {
  type    = string
  default = ""
}
