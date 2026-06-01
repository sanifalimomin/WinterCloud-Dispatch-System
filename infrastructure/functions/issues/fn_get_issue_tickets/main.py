import json
import os

import functions_framework
from google.cloud import firestore
from google.cloud.firestore_v1.base_query import FieldFilter

db = firestore.Client()

API_KEY = os.environ.get("WCDS_API_KEY", "")


@functions_framework.http
def get_issue_tickets(request):
    # If ?id=X → return single ticket with message history
    # If ?user_id=X → return list of tickets the user participates in
    if request.method == "OPTIONS":
        return cors_response("", 204)

    if request.method != "GET":
        return cors_response({"error": "Method not allowed"}, 405)

    if request.headers.get("x-api-key") != API_KEY:
        return cors_response({"error": "Unauthorized"}, 401)

    ticket_id = (request.args.get("id") or "").strip()
    user_id = (request.args.get("user_id") or "").strip()

    if ticket_id:
        return _get_single(ticket_id)

    if user_id:
        return _get_list(user_id)

    return cors_response({"error": "Either id or user_id query parameter is required"}, 400)


def _get_single(ticket_id):
    ticket_ref = db.collection("issue_tickets").document(ticket_id)
    ticket_doc = ticket_ref.get()

    if not ticket_doc.exists:
        return cors_response({"error": "Issue ticket not found"}, 404)

    ticket_data = ticket_doc.to_dict()

    for field in ("created_at", "last_updated_at"):
        if field in ticket_data and hasattr(ticket_data[field], "isoformat"):
            ticket_data[field] = ticket_data[field].isoformat()

    messages = []
    for msg in ticket_ref.collection("messages").order_by("sent_at").stream():
        msg_data = msg.to_dict()
        if "sent_at" in msg_data and hasattr(msg_data["sent_at"], "isoformat"):
            msg_data["sent_at"] = msg_data["sent_at"].isoformat()
        messages.append(msg_data)

    ticket_data["messages"] = messages
    return cors_response(ticket_data, 200)


def _last_updated_sort_key(raw):
    """Firestore Timestamp or None → sortable number (newest first)."""
    if raw is None:
        return 0.0
    if hasattr(raw, "timestamp"):
        return float(raw.timestamp())
    return 0.0


def _get_list(user_id):
    # array_contains + order_by on another field needs a composite index.
    # Query by participant only, then sort in memory (no index required; fine for typical list sizes).
    ref = db.collection("issue_tickets")
    query = ref.where(filter=FieldFilter("participant_ids", "array_contains", user_id))

    rows = []
    for doc in query.stream():
        data = doc.to_dict()
        lu_raw = data.get("last_updated_at")
        last_updated = lu_raw
        if hasattr(lu_raw, "isoformat"):
            last_updated = lu_raw.isoformat()
        rows.append(
            (
                _last_updated_sort_key(lu_raw),
                {
                    "issue_ticket_id": data["issue_ticket_id"],
                    "title": data.get("title", ""),
                    "booking_reference_code": data.get("booking_reference_code", ""),
                    "status": data.get("status", "open"),
                    "last_updated_at": last_updated,
                },
            )
        )

    rows.sort(key=lambda x: x[0], reverse=True)
    tickets = [item[1] for item in rows]

    return cors_response({"issue_tickets": tickets}, 200)


def cors_response(body, status_code):
    headers = {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "GET, OPTIONS",
        "Access-Control-Allow-Headers": "x-api-key, Content-Type",
        "Content-Type": "application/json",
    }
    payload = json.dumps(body) if isinstance(body, (dict, list)) else body
    return payload, status_code, headers
