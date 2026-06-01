output "agent_id" {
  description = "Dialogflow CX agent ID"
  value       = google_dialogflow_cx_agent.agent.name
}

output "setup_instructions" {
  description = "Setup instructions for Dialogflow CX"
  value = <<EOT
Dialogflow CX Agent Setup:
1. Go to https://dialogflow.cloud.google.com/cx
2. Agent created: ${var.agent_display_name}
3. Restore intents: Agent menu -> Restore -> upload ZIP of backend/config/dialogflow-agent/
4. Add webhook in Manage -> Webhooks pointing to your dialogflow_webhook_url output
EOT
}
