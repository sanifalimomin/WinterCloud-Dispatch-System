import json
import uuid
import os

import functions_framework
from google.cloud import pubsub_v1

publisher = pubsub_v1.PublisherClient()

PROJECT_ID = os.environ.get("GCP_PROJECT_ID", "")
PUBSUB_TOPIC = os.environ.get("PUBSUB_TOPIC", "wcds-issues")
API_KEY = os.environ.get("WCDS_API_KEY", "")


@functions_framework.http
def create_issue_ticket(request):
    # Validates the request, publishes the issue to Pub/Sub, and returns the pre-generated issue_ticket_id
    if request.method == "OPTIONS":
        return cors_response("", 204)

    if request.method != "POST":
        return cors_response({"error": "Method not allowed"}, 405)

    if request.headers.get("x-api-key") != API_KEY:
        return cors_response({"error": "Unauthorized"}, 401)

    body = request.get_json(silent=True)
    if not body:
        return cors_response({"error": "Request body required"}, 400)

    booking_reference_code = (body.get("booking_reference_code") or "").strip()
    title = (body.get("title") or "").strip()

    if not booking_reference_code:
        return cors_response({"error": "booking_reference_code is required"}, 400)
    if not title:
        return cors_response({"error": "title is required"}, 400)

    issue_ticket_id = str(uuid.uuid4())

    topic_path = publisher.topic_path(PROJECT_ID, PUBSUB_TOPIC)
    message = json.dumps({
        "issue_ticket_id": issue_ticket_id,
        "booking_reference_code": booking_reference_code,
        "title": title,
    }).encode("utf-8")
    publisher.publish(topic_path, message)

    return cors_response({"issue_ticket_id": issue_ticket_id, "status": "pending"}, 202)


def cors_response(body, status_code):
    # Returns a JSON response with CORS headers
    headers = {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers": "x-api-key, Content-Type",
        "Content-Type": "application/json",
    }
    payload = json.dumps(body) if isinstance(body, dict) else body
    return payload, status_code, headers
