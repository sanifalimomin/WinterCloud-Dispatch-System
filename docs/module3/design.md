# Module 3 — Design

**Author:** Vishwa
**Date:** February 2026

Module 3 is the issue ticket and messaging system for WCDS. It runs on GCP using Cloud Functions, Pub/Sub, and Firestore.

---

## What It Does

When a client has a problem with a booking they can raise an issue ticket. The ticket is a shared thread between the client, the dispatch operator, and the worker assigned to that booking. All three can send and read messages on the same ticket.

Ticket creation goes through a Pub/Sub topic (`wcds-concerns`). The HTTP function publishes the concern and returns immediately, while a separate Pub/Sub-triggered subscriber does the actual Firestore write and notifies the operator and worker. All other operations (messaging, reads) are direct HTTP functions.

This module is backend-facing — it is called by other backend services, not directly by the browser. Authentication is done with a shared API key (`x-api-key` header).

---

## Architecture

```mermaid
flowchart TD
    Caller["Backend Caller\n(x-api-key header)"]

    subgraph GCP ["GCP Cloud Functions"]
        CIT["create_issue_ticket\nHTTP POST"]
        CITR["create_issue_ticket_receiver\nPub/Sub trigger"]
        SM["send_message\nHTTP POST"]
        GIT["get_issue_ticket\nHTTP GET"]
        GITS["get_issue_tickets\nHTTP GET"]
    end

    PS["Pub/Sub Topic\nwcds-concerns"]
    FS[("Firestore\nissue_tickets")]
    M15["Module 1.5\nBooking API"]
    M4["Module 4\nNotification Trigger"]

    Caller -->|POST /create_issue_ticket| CIT
    Caller -->|POST /send_message| SM
    Caller -->|GET /get_issue_ticket| GIT
    Caller -->|GET /get_issue_tickets| GITS

    CIT -->|publish concern + pre-generated ID| PS
    CIT -->|202 pending + issue_ticket_id| Caller

    PS -->|trigger| CITR

    CITR -->|GET booking_reference_code| M15
    CITR -->|write issue ticket| FS
    CITR -->|NEW_MESSAGE_CONCERN| M4

    SM -->|check participant_ids| FS
    SM -->|write message subcollection\nupdate last_updated_at| FS
    SM -->|NEW_MESSAGE_REPLY| M4

    GIT -->|read ticket + messages subcollection| FS
    GITS -->|query array_contains participant_ids\norder by last_updated_at| FS
```

---

## Cloud Functions (5)

**create_issue_ticket**
- HTTP POST
- Accepts `booking_reference_code` and `title`
- Pre-generates a `issue_ticket_id` UUID
- Publishes the concern to the `wcds-concerns` Pub/Sub topic
- Returns `{"issue_ticket_id": "...", "status": "pending"}` immediately (ticket creation is async)

**create_issue_ticket_receiver**
- Pub/Sub trigger — subscribed to `wcds-concerns` topic
- Receives the concern message from Pub/Sub
- Calls the Module 1.5 booking API to get the client, operator, and worker IDs
- Saves the issue ticket to Firestore using the pre-generated `issue_ticket_id`
- Notifies the operator and worker via Module 4

**send_message**
- HTTP POST
- Accepts `sender_id`, `issue_ticket_id`, `message_text`
- Checks that `sender_id` is in the ticket's `participant_ids` before writing
- Saves the message to a subcollection under the ticket
- Updates `last_updated_at` on the ticket
- Notifies all other participants via Module 4
- Returns `{"status": "sent"}`

**get_issue_ticket**
- HTTP GET
- Accepts `id` as a query param
- Returns the full ticket document with all fields and a `messages` array
- No participant check — any caller with a valid API key can fetch any ticket

**get_issue_tickets**
- HTTP GET
- Accepts `user_id` as a query param
- Returns all tickets where `user_id` is in `participant_ids`, sorted by most recently updated
- Returns only id, title, booking_reference_code, and status (not the full messages)

---

## Pub/Sub

**Topic:** `wcds-concerns`

`create_issue_ticket` publishes a JSON message to this topic:

```json
{
  "issue_ticket_id": "pre-generated-uuid",
  "booking_reference_code": "BK-2026-001",
  "title": "Worker has not arrived"
}
```

`create_issue_ticket_receiver` is deployed with `--trigger-topic=wcds-concerns`. GCP automatically creates a push subscription when the function is deployed. The subscriber decodes the base64 Pub/Sub message payload and processes it.

Create the topic before first deployment:
```bash
gcloud pubsub topics create wcds-concerns --project=wcds-488704
```

---

## Firestore Schema

**Collection: `issue_tickets`**

| Field | Type | Notes |
|---|---|---|
| `issue_ticket_id` | string | UUID, also the document ID |
| `title` | string | Short description of the issue |
| `booking_reference_code` | string | The booking this is about |
| `client_id` | string | User ID of the client |
| `operator_id` | string | User ID of the operator |
| `worker_id` | string | User ID of the worker (optional) |
| `participant_ids` | array of strings | All three IDs combined — used for Firestore array_contains queries |
| `status` | string | `"open"` or `"resolved"` |
| `created_at` | timestamp | When the ticket was created |
| `last_updated_at` | timestamp | Updated every time a message is sent |

**Subcollection: `issue_tickets/{id}/messages`**

| Field | Type | Notes |
|---|---|---|
| `message_id` | string | Auto-generated Firestore ID |
| `sender_id` | string | User ID of whoever sent this |
| `message_text` | string | Message content |
| `sent_at` | string | ISO 8601 timestamp |

**Firestore index required:**
`get_issue_tickets` uses `array_contains` on `participant_ids` combined with `order_by` on `last_updated_at`. Firestore requires a composite index for this — create it in the Firebase console when prompted.

---

## HTTP API

All endpoints require `x-api-key: {WCDS_API_KEY}` header.

| Method | Path | What It Does |
|---|---|---|
| `POST` | `/create_issue_ticket` | Publish concern to Pub/Sub, return pending ticket ID |
| `POST` | `/send_message` | Send a message on an existing ticket |
| `GET` | `/get_issue_ticket?id={id}` | Get full ticket with message history |
| `GET` | `/get_issue_tickets?user_id={id}` | List all tickets for a user |

**POST /create_issue_ticket body:**
```json
{
  "booking_reference_code": "BK-2026-001",
  "title": "Worker has not arrived"
}
```
Response (202 Accepted):
```json
{ "issue_ticket_id": "uuid", "status": "pending" }
```
The ticket appears in Firestore after `create_issue_ticket_receiver` processes the Pub/Sub message (typically within 1–2 seconds).

**POST /send_message body:**
```json
{
  "sender_id": "user_abc",
  "issue_ticket_id": "uuid",
  "message_text": "Hello, where is the worker?"
}
```
Response:
```json
{ "status": "sent" }
```

**GET /get_issue_ticket?id={id}** response:
```json
{
  "issue_ticket_id": "uuid",
  "title": "Worker has not arrived",
  "booking_reference_code": "BK-2026-001",
  "client_id": "user_abc",
  "operator_id": "user_op1",
  "worker_id": "user_wk1",
  "participant_ids": ["user_abc", "user_op1", "user_wk1"],
  "status": "open",
  "created_at": "2026-02-18T14:00:00Z",
  "last_updated_at": "2026-02-18T14:30:00Z",
  "messages": [
    {
      "message_id": "auto-id",
      "sender_id": "user_abc",
      "message_text": "The worker has not arrived yet.",
      "sent_at": "2026-02-18T14:00:00Z"
    }
  ]
}
```

**GET /get_issue_tickets?user_id={id}** response:
```json
{
  "issue_tickets": [
    {
      "issue_ticket_id": "uuid",
      "title": "Worker has not arrived",
      "booking_reference_code": "BK-2026-001",
      "status": "open"
    }
  ]
}
```

---

## Notification Events

Module 3 calls Module 4's `POST /notifications/trigger` endpoint after write operations. This is triggered by `create_issue_ticket_receiver` (for new tickets) and `send_message` (for replies).

| Event | Triggered By | Recipients |
|---|---|---|
| `NEW_MESSAGE_CONCERN` | `create_issue_ticket_receiver` | Operator + Worker |
| `NEW_MESSAGE_REPLY` | `send_message` | All participants except sender |

Both calls use `x-api-key: {WCDS_API_KEY}` and the `NOTIFICATION_TRIGGER_URL` env var.

---

## Environment Variables

| Variable | Used By | What It Is |
|---|---|---|
| `WCDS_API_KEY` | All functions | Shared key — callers must send this in `x-api-key` header |
| `GCP_PROJECT_ID` | `create_issue_ticket` | GCP project — needed to build the Pub/Sub topic path |
| `PUBSUB_TOPIC` | `create_issue_ticket` | Pub/Sub topic name (default: `wcds-concerns`) |
| `BOOKING_API_URL` | `create_issue_ticket_receiver` | Base URL for Module 1.5 booking lookup |
| `NOTIFICATION_TRIGGER_URL` | `create_issue_ticket_receiver`, `send_message` | Full URL for Module 4 notification trigger |

---

## Booking Lookup (Module 1.5)

`create_issue_ticket_receiver` calls Module 1.5 to resolve the operator and worker IDs for a booking:

```
GET {BOOKING_API_URL}/{booking_reference_code}
x-api-key: {WCDS_API_KEY}
```

Expected response:
```json
{
  "booking_reference_code": "BK-2026-001",
  "client_id": "user_abc",
  "operator_id": "user_op1",
  "worker_ids": ["user_wk1"],
  "service_id": "SVC-001",
  "status": "scheduled"
}
```

Only the first `worker_ids` entry is used (one worker per ticket).

---

## Deployment

GCP Cloud Functions gen2, Python 3.11, deployed with `module3/deploy.sh`. The script hashes each function's source and skips unchanged functions. HTTP functions use `--trigger-http`, the Pub/Sub subscriber uses `--trigger-topic`.

```bash
GCP_PROJECT_ID=wcds-488704 GCP_REGION=europe-west1 module3/deploy.sh
```
