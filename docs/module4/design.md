# Module 4 — Design

**Author:** Vishwa
**Date:** March 2026

Module 4 is the notification system for WCDS. It runs on AWS using Lambda, SNS, SQS, DynamoDB, and SES.

---

## What It Does

When any backend module needs to send a notification, it calls Module 4's trigger endpoint. Module 4 then fans the notification out to two parallel pipelines: one that sends an email via SES, and one that saves the notification to DynamoDB so the frontend can display it. Notifications have an `is_read` flag so the frontend can highlight unread ones.

All three HTTP endpoints are backend-only — the frontend never calls Module 4 directly. The frontend communicates only with its own backend (Module 1, 1.5, etc.), which holds the shared API key and proxies get/mark-read requests to Module 4 on the frontend's behalf.

All HTTP endpoints require a shared API key (`x-api-key` header).

---

## Architecture

```mermaid
flowchart TD
    Frontend["Frontend"]
    Backend["Backend Module\n(x-api-key header)"]

    subgraph AWS ["AWS Lambda — Module 4"]
        NT["notification_trigger\nHTTP POST"]
        ES["email_sender\nSQS trigger"]
        NB["notification_save\nSQS trigger"]
        GN["get_notifications\nHTTP GET"]
        MR["mark_read\nHTTP PATCH"]
    end

    SNS["SNS Topic\nwcds-notifications"]
    EQ["SQS Queue\nwcds-email-queue"]
    NQ["SQS Queue\nwcds-notification-queue"]
    DDB[("DynamoDB\nwcds_notifications")]
    SES["AWS SES\nEmail"]

    Frontend -->|get/mark notifications| Backend
    Backend -->|POST /notifications/trigger| NT
    Backend -->|GET /notifications?user_id=| GN
    Backend -->|PATCH /notifications/id/read| MR

    NT -->|publish per recipient| SNS
    NT -->|200 ok| Backend

    SNS -->|fan out| EQ
    SNS -->|fan out| NQ

    EQ -->|trigger| ES
    NQ -->|trigger| NB

    ES -->|send email| SES

    NB -->|write notification| DDB

    DDB -->|notifications| GN
    MR -->|update is_read| DDB
```

---

## Lambda Functions (5)

**notification_trigger**
- HTTP POST
- Accepts `event_type`, `recipients` (array of `{user_id, email}`), `payload` (`title`, `body`, `metadata`)
- Publishes one SNS message per recipient
- Returns `{"status": "ok"}` immediately — email and in-app delivery happen asynchronously

**email_sender**
- SQS trigger — subscribed to `wcds-email-queue`
- Receives SNS notification message from the queue
- Reads the `email` field directly from the SNS message payload
- Sends a plain-text email via AWS SES
- Skips silently if email is missing from the payload

**notification_save**
- SQS trigger — subscribed to `wcds-notification-queue`
- Receives SNS notification message from the queue
- Writes the notification to `wcds_notifications` DynamoDB table
- Sets `is_read = false`

**get_notifications**
- HTTP GET
- Accepts `user_id` as a query param
- Returns all notifications for that user sorted newest first
- Called by the backend on behalf of the frontend (never called directly by the frontend)

**mark_read**
- HTTP PATCH
- Path: `/notifications/{id}/read`
- Accepts `user_id` as a query param
- Updates `is_read = true` on the given notification
- Called by the backend on behalf of the frontend (never called directly by the frontend)

---

## SNS / SQS

**Topic:** `wcds-notifications`

`notification_trigger` publishes one message per recipient to this topic:

```json
{
  "event_type": "BOOKING_CREATED",
  "user_id": "user_abc",
  "email": "user@example.com",
  "title": "New booking request",
  "body": "Your booking BK-2026-001 has been received.",
  "metadata": { "booking_reference_code": "BK-2026-001" }
}
```

SNS fans the message out to two SQS queues simultaneously:

| Queue | Consumer | Purpose |
|---|---|---|
| `wcds-email-queue` | `email_sender` | Sends email via SES |
| `wcds-notification-queue` | `notification_save` | Saves to DynamoDB |

Both queues use standard (not FIFO) delivery. The SQS messages contain the SNS envelope — `email_sender` and `notification_save` parse `record['body']['Message']` to get the actual payload.

Create the topic and queues before first deployment:
```bash
aws sns create-topic --name wcds-notifications --region us-east-1
aws sqs create-queue --queue-name wcds-email-queue --region us-east-1
aws sqs create-queue --queue-name wcds-notification-queue --region us-east-1
```

---

## DynamoDB Schema

**Table: `wcds_notifications`**

| Field | Type | Notes |
|---|---|---|
| `user_id` | string | Partition key |
| `notification_id` | string | Sort key — UUID |
| `event_type` | string | e.g. `BOOKING_CREATED` |
| `title` | string | Short notification title |
| `body` | string | Notification body text |
| `metadata` | map | Context data e.g. `{ "booking_reference_code": "BK-001" }` |
| `is_read` | boolean | `false` by default |
| `created_at` | string | ISO 8601 timestamp |

`get_notifications` queries by `user_id` (partition key) with `ScanIndexForward=False` to return newest first.

---

## HTTP API

All endpoints require `x-api-key: {WCDS_API_KEY}` header.

| Method | Path | What It Does |
|---|---|---|
| `POST` | `/notifications/trigger` | Publish notification to SNS per recipient |
| `GET` | `/notifications?user_id={id}` | Get all notifications for a user |
| `PATCH` | `/notifications/{id}/read?user_id={id}` | Mark a notification as read |

**POST /notifications/trigger body:**
```json
{
  "event_type": "BOOKING_CREATED",
  "recipients": [
    { "user_id": "user_abc", "email": "user@example.com" },
    { "user_id": "user_op1", "email": "operator@example.com" }
  ],
  "payload": {
    "title": "New booking request",
    "body": "Your booking BK-2026-001 has been received.",
    "metadata": { "booking_reference_code": "BK-2026-001" }
  }
}
```
Response (200):
```json
{ "status": "ok" }
```

**GET /notifications?user_id={id}** response:
```json
{
  "notifications": [
    {
      "user_id": "user_abc",
      "notification_id": "uuid",
      "event_type": "BOOKING_CREATED",
      "title": "New booking request",
      "body": "Your booking BK-2026-001 has been received.",
      "metadata": { "booking_reference_code": "BK-2026-001" },
      "is_read": false,
      "created_at": "2026-03-07T10:00:00Z"
    }
  ]
}
```

**PATCH /notifications/{id}/read?user_id={id}** response:
```json
{ "status": "updated" }
```

---

## Notification Event Types

| `event_type` | Triggered By | Recipients |
|---|---|---|
| `REGISTRATION` | Module 1 | New user + Admin |
| `LOGIN` | Module 1 | User themselves |
| `BOOKING_CREATED` | Module 1.5 | Client + Operator |
| `WORKER_ASSIGNED` | Module 1.5 | Worker + Client + Operator |
| `BOOKING_REJECTED` | Module 1.5 | Client + Operator |
| `SERVICE_MODIFIED` | Module 1.5 | Operator + affected Clients |
| `TASK_STARTED` | Module 1.5 | Client + Operator |
| `TASK_COMPLETED` | Module 1.5 | Client + Operator |
| `FEEDBACK_RECEIVED` | Module 5 | Operator + Worker |
| `NEW_MESSAGE_CONCERN` | Module 3 | Operator + Worker |
| `NEW_MESSAGE_REPLY` | Module 3 | All participants except sender |

---

## Environment Variables

| Variable | Used By | What It Is |
|---|---|---|
| `WCDS_API_KEY` | `notification_trigger`, `get_notifications`, `mark_read` | Shared key — backend modules send this in `x-api-key` header; never exposed to the frontend |
| `SNS_TOPIC_ARN` | `notification_trigger` | Full ARN of the `wcds-notifications` SNS topic |
| `NOTIFICATIONS_TABLE` | `notification_save`, `get_notifications`, `mark_read` | DynamoDB table name (default: `wcds_notifications`) |
| `SES_SENDER_EMAIL` | `email_sender` | Verified SES sender address |

---

## Deployment

AWS Lambda, Python 3.11, deployed with `module4/deploy.sh`. The script hashes each function's source and skips unchanged functions. HTTP functions are exposed via AWS API Gateway HTTP API. SQS-triggered functions are wired to their queues via Lambda event source mappings.

```bash
AWS_ACCOUNT_ID=123456789012 AWS_REGION=us-east-1 module4/deploy.sh
```
