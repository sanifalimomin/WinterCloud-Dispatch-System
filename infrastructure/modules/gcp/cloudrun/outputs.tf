output "backend_url" {
  description = "Public HTTPS URL of the Cloud Run backend"
  value       = google_cloud_run_v2_service.backend.uri
}

output "image_uri" {
  description = "Artifact Registry image URI — push your Docker image here"
  value       = "${var.region}-docker.pkg.dev/${var.project_id}/wcds-backend/wcds-backend-${var.environment}:latest"
}
