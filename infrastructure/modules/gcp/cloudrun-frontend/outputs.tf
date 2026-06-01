output "frontend_url" {
  description = "Public HTTPS URL of the frontend Cloud Run service"
  value       = google_cloud_run_v2_service.frontend.uri
}

output "image_uri" {
  description = "Resolved container image URI for this service"
  value       = local.image
}
