variable "aws_region" {
  type        = string
  default     = "us-east-1"
}

variable "environment" {
  type        = string
}

variable "wcds_api_key" {
  type        = string
  sensitive   = true
}

variable "ses_sender_email" {
  type        = string
}
