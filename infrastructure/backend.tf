terraform {
  required_version = ">= 1.5.0"

  backend "gcs" {
    bucket = "wcds-terraform-tfstate"
    prefix = "terraform/state"
  }

  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 5.0"
    }
    google-beta = {
      source  = "hashicorp/google-beta"
      version = "~> 5.0"
    }
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

locals {
  gcp_credentials = var.gcp_credentials_path != "" ? file(var.gcp_credentials_path) : null
}

provider "google" {
  credentials = local.gcp_credentials
  project     = var.gcp_project_id
  region      = var.gcp_region
}

provider "google-beta" {
  credentials = local.gcp_credentials
  project     = var.gcp_project_id
  region      = var.gcp_region
}

provider "aws" {
  region  = var.aws_region
  profile = var.aws_profile
}
