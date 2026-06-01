import base64
import json
import os
import requests
from datetime import datetime, timezone

import functions_framework
from google.cloud import firestore

db = firestore.Client()

NOTIFICATION_TRIGGER_URL = os.environ.get("NOTIFICATION_TRIGGER_URL", "")
API_KEY = os.environ.get("WCDS_API_KEY", "")


@functions_framework.cloud_event
def create_issue_ticket_receiver(cloud_event):
    # Receives an issue from Pub/Sub, looks up the booking in Firestore, saves the issue ticket, then notifies participants
    raw = base64.b64decode(cloud_event.data["message"]["data"]).decode("utf-8")
    msg = json.loads(raw)

    issue_ticket_id = msg["issue_ticket_id"]
    booking_reference_code = msg["booking_reference_code"]
    title = msg["title"]

    booking_doc = db.collection("bookings").document(booking_reference_code).get()
    if not booking_doc.exists:
        return

    booking = booking_doc.to_dict()
    client_id = booking.get("client_id")
    operator_id = booking.get("operator_id")

    now = datetime.now(timezone.utc)
    participant_ids = [p for p in [client_id, operator_id] if p]

    ticket_data = {
        "issue_ticket_id": issue_ticket_id,
        "title": title,
        "booking_reference_code": booking_reference_code,
        "client_id": client_id,
        "operator_id": operator_id,
        "participant_ids": participant_ids,
        "status": "open",
        "created_at": now,
        "last_updated_at": now,
    }

    db.collection("issue_tickets").document(issue_ticket_id).set(ticket_data)

    recipients = [{"user_id": uid} for uid in participant_ids]

    try:
        requests.post(
            NOTIFICATION_TRIGGER_URL,
            json={
                "event_type": "NEW_MESSAGE_ISSUE",
                "recipients": recipients,
                "payload": {
                    "title": title,
                    "body": f"A new issue ticket has been raised for booking {booking_reference_code}.",
                    "metadata": {
                        "issue_ticket_id": issue_ticket_id,
                        "booking_reference_code": booking_reference_code,
                    },
                },
            },
            headers={"x-api-key": API_KEY, "Content-Type": "application/json"},
            timeout=10,
        )
    except Exception:
        pass
