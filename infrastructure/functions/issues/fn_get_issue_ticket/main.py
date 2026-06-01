import json
import os

import functions_framework
from google.cloud import firestore

db = firestore.Client()

API_KEY = os.environ.get("WCDS_API_KEY", "")


@functions_framework.http
def get_issue_ticket(request):
    # Returns a single issue ticket with its full message history
    if request.method == "OPTIONS":
        return cors_response("", 204)

    if request.method != "GET":
        return cors_response({"error": "Method not allowed"}, 405)

    if request.headers.get("x-api-key") != API_KEY:
        return cors_response({"error": "Unauthorized"}, 401)

    issue_ticket_id = (request.args.get("id") or "").strip()
    if not issue_ticket_id:
        return cors_response({"error": "id query parameter is required"}, 400)

    ticket_ref = db.collection("issue_tickets").document(issue_ticket_id)
    ticket_doc = ticket_ref.get()

    if not ticket_doc.exists:
        return cors_response({"error": "Issue ticket not found"}, 404)

    ticket_data = ticket_doc.to_dict()

    for field in ("created_at", "last_updated_at"):
        if field in ticket_data and hasattr(ticket_data[field], "isoformat"):
            ticket_data[field] = ticket_data[field].isoformat()

    messages = []
    for msg in ticket_ref.collection("messages").order_by("sent_at").stream():
        messages.append(msg.to_dict())

    ticket_data["messages"] = messages

    return cors_response(ticket_data, 200)


def cors_response(body, status_code):
    # Returns a JSON response with CORS headers
    headers = {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "GET, OPTIONS",
        "Access-Control-Allow-Headers": "x-api-key, Content-Type",
        "Content-Type": "application/json",
    }
    payload = json.dumps(body) if isinstance(body, dict) else body
    return payload, status_code, headers
