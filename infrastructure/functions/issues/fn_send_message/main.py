import json
import os
import requests
from datetime import datetime, timezone

import functions_framework
from google.cloud import firestore

db = firestore.Client()

NOTIFICATION_TRIGGER_URL = os.environ.get("NOTIFICATION_TRIGGER_URL", "")
API_KEY = os.environ.get("WCDS_API_KEY", "")


@functions_framework.http
def send_message(request):
    # Saves a new message to an existing issue ticket and notifies all other participants
    if request.method == "OPTIONS":
        return cors_response("", 204)

    if request.method != "POST":
        return cors_response({"error": "Method not allowed"}, 405)

    if request.headers.get("x-api-key") != API_KEY:
        return cors_response({"error": "Unauthorized"}, 401)

    body = request.get_json(silent=True)
    if not body:
        return cors_response({"error": "Request body required"}, 400)

    sender_id = (body.get("sender_id") or "").strip()
    issue_ticket_id = (body.get("issue_ticket_id") or "").strip()
    message_text = (body.get("message_text") or "").strip()

    if not sender_id:
        return cors_response({"error": "sender_id is required"}, 400)
    if not issue_ticket_id:
        return cors_response({"error": "issue_ticket_id is required"}, 400)
    if not message_text:
        return cors_response({"error": "message_text is required"}, 400)

    ticket_ref = db.collection("issue_tickets").document(issue_ticket_id)
    ticket_doc = ticket_ref.get()

    if not ticket_doc.exists:
        return cors_response({"error": "Issue ticket not found"}, 404)

    ticket_data = ticket_doc.to_dict()

    if sender_id not in ticket_data.get("participant_ids", []):
        return cors_response({"error": "Forbidden"}, 403)

    now = datetime.now(timezone.utc)

    msg_ref = ticket_ref.collection("messages").document()
    msg_ref.set({
        "message_id": msg_ref.id,
        "sender_id": sender_id,
        "message_text": message_text,
        "sent_at": now.isoformat(),
    })

    ticket_ref.update({"last_updated_at": now})

    client_id = ticket_data["client_id"]
    operator_id = ticket_data["operator_id"]
    worker_id = ticket_data.get("worker_id")
    booking_reference_code = ticket_data["booking_reference_code"]

    all_participants = [
        {"user_id": client_id},
        {"user_id": operator_id},
    ]
    if worker_id:
        all_participants.append({"user_id": worker_id})

    recipients = [p for p in all_participants if p["user_id"] != sender_id]

    try:
        requests.post(
            NOTIFICATION_TRIGGER_URL,
            json={
                "event_type": "NEW_MESSAGE_REPLY",
                "recipients": recipients,
                "payload": {
                    "title": "New message",
                    "body": f"You have a new message on issue ticket for booking {booking_reference_code}.",
                    "metadata": {
                        "issue_ticket_id": issue_ticket_id,
                        "booking_reference_code": booking_reference_code,
                        "ticket_title": ticket_data.get("title", ""),
                        "message_text": message_text,
                    },
                },
            },
            headers={"x-api-key": API_KEY, "Content-Type": "application/json"},
            timeout=10,
        )
    except Exception:
        pass

    return cors_response({"status": "sent"}, 200)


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
