resource "google_project_service" "dialogflow" {
  project = var.project_id
  service = "dialogflow.googleapis.com"
  
  disable_on_destroy = false
}

resource "google_dialogflow_cx_agent" "agent" {
  project        = var.project_id
  display_name   = var.agent_display_name
  location       = var.region
  default_language_code = "en"
  time_zone      = "UTC"
  description    = "WCDS Virtual Assistant Agent"
  
  depends_on = [google_project_service.dialogflow]
}

resource "null_resource" "dialogflow_setup_instructions" {
  triggers = {
    agent_id = google_dialogflow_cx_agent.agent.id
  }

  provisioner "local-exec" {
    command = <<EOT
      echo "------------------------------------------------------------"
      echo "Dialogflow CX Agent Created: ${google_dialogflow_cx_agent.agent.display_name}"
      echo "Agent ID: ${google_dialogflow_cx_agent.agent.id}"
      echo ""
      echo "Next Steps to Import Intents:"
      echo "1. Go to: https://dialogflow.cloud.google.com/cx/projects/${var.project_id}/locations/${var.region}/agents"
      echo "2. Click on the agent: ${var.agent_display_name}"
      echo "3. Click on the three dots (next to the agent name) -> 'Restore'"
      echo "4. Zip the contents of 'backend/config/dialogflow-agent/'"
      echo "5. Upload the ZIP file to restore all intents and flows."
      echo "6. Update your Webhook URL in the 'Webhooks' tab to your DialogflowWebhook Cloud Function URL"
      echo "------------------------------------------------------------"
    EOT
  }
}

