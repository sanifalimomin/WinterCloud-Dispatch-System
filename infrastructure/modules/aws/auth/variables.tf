variable "aws_region" {
  type        = string
  default     = "us-east-1"
}

variable "environment" {
  type        = string
}

variable "ses_sender_email" {
  type        = string
  default     = ""
}
