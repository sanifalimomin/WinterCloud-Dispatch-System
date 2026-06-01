# Module 3 — Testplan

This testplan explains how to test the five Module 3 Cloud Functions against GCP using a local ngrok server to simulate the external APIs (Module 1.5 booking lookup and Module 4 notification trigger).

---

## How It Works

The flow for creating an issue ticket now goes through Pub/Sub:

```
POST /create_issue_ticket  →  publishes to wcds-concerns topic
                                         ↓
                           create_issue_ticket_receiver (Pub/Sub subscriber)
                                         ↓
                               Firestore write + Module 4 notify
```

The relevant external URLs used at runtime:

| Variable | Used By | What it points to |
|---|---|---|
| `BOOKING_API_URL` | `create_issue_ticket_receiver` | `GET /internal/bookings/{code}` — Module 1.5 |
| `NOTIFICATION_TRIGGER_URL` | `create_issue_ticket_receiver`, `send_message` | `POST /notifications/trigger` — Module 4 |

During testing you run a local Flask server (`test_module3/server.py`) that fakes both of those endpoints, then expose it publicly with **ngrok** so the deployed GCP functions can reach it.

---

## Prerequisites

- Python 3.11+
- [ngrok](https://ngrok.com/download) installed and authenticated (`ngrok config add-authtoken <your-token>`)
- `gcloud` CLI authenticated and pointing at your project
- GCP project: `wcds-488704`, region: `europe-west1`
- Cloud Firestore database created in Native mode (same region)
- Firestore composite index on `issue_tickets`: `participant_ids` (Array, ASC) + `last_updated_at` (DESC) — required for `get_issue_tickets`
- Pub/Sub topic `wcds-concerns` created (see below)

**Create the Pub/Sub topic (one-time setup):**
```bash
gcloud pubsub topics create wcds-concerns --project=wcds-488704
```

GCP automatically creates the push subscription when `create_issue_ticket_receiver` is deployed with `--trigger-topic`. You don't need to create the subscription manually.

To update environment variables only (without redeploying source):
```bash
for fn in create_issue_ticket create_issue_ticket_receiver send_message get_issue_ticket get_issue_tickets; do
  gcloud run services update $fn \
    --env-vars-file module3/.env.yaml \
    --region europe-west1 \
    --project wcds-488704
done
```

To generate a secure API key:
```bash
python3 -c "import secrets; print(secrets.token_hex(32))"
```

---

## Step 1 — Start the local mock server

```bash
cd module3/test_module3
pip install -r requirements.txt
python server.py
```

The server listens on `http://localhost:5000`. It responds to:

- `GET /internal/bookings/<any_code>` → returns a fake booking with `test-client-001`, `test-operator-001`, `test-worker-001`
- `POST /notifications/trigger` → prints the payload and returns `{"status": "ok"}`

---

## Step 2 — Expose it with ngrok

In a second terminal:

```bash
ngrok http 5000
```

ngrok will print a public URL like `https://abcd-1234.ngrok-free.app`. Copy it.

---

## Step 3 — Set up .env.yaml

Copy the example and fill in your values:

```bash
cp module3/.env.yaml.example module3/.env.yaml
```

Edit `module3/.env.yaml`:

```yaml
WCDS_API_KEY: "any-string-for-testing"
GCP_PROJECT_ID: "wcds-488704"
PUBSUB_TOPIC: "wcds-concerns"
BOOKING_API_URL: "https://abcd-1234.ngrok-free.app/internal/bookings"
NOTIFICATION_TRIGGER_URL: "https://abcd-1234.ngrok-free.app/notifications/trigger"
```

`GCP_PROJECT_ID` and `PUBSUB_TOPIC` are needed by `create_issue_ticket` to build the Pub/Sub topic path. Replace the ngrok URL with the one you got in Step 2.

---

## Step 4 — Deploy the functions

From the repo root:

```bash
chmod +x module3/deploy.sh
GCP_PROJECT_ID=wcds-488704 GCP_REGION=europe-west1 deploy.sh
```

The script deploys all five functions. HTTP functions use `--trigger-http`. `create_issue_ticket_receiver` uses `--trigger-topic=wcds-concerns` — GCP will automatically create the Pub/Sub push subscription for it.

The script computes a hash of each function's source files and skips deployment if nothing has changed.

To redeploy a single HTTP function manually:
```bash
gcloud functions deploy get_issue_ticket \
  --gen2 \
  --runtime=python311 \
  --region=europe-west1 \
  --project=wcds-488704 \
  --source=module3/fn_get_issue_ticket \
  --entry-point=get_issue_ticket \
  --trigger-http \
  --allow-unauthenticated \
  --env-vars-file=module3/.env.yaml
```

To redeploy `create_issue_ticket_receiver` manually:
```bash
gcloud functions deploy create_issue_ticket_receiver \
  --gen2 \
  --runtime=python311 \
  --region=europe-west1 \
  --project=wcds-488704 \
  --source=module3/fn_create_issue_ticket_receiver \
  --entry-point=create_issue_ticket_receiver \
  --trigger-topic=wcds-concerns \
  --env-vars-file=module3/.env.yaml
```

---

## Step 5 — Test the endpoints with curl

Replace `YOUR_API_KEY` with the value you set in `.env.yaml` and `FUNCTION_URL` with the URL shown after deploying (or from the GCP console).

### Create an issue ticket

```bash
curl -X POST https://FUNCTION_URL/create_issue_ticket \
  -H "x-api-key: YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "booking_reference_code": "BK-2026-001",
    "title": "Worker has not arrived"
  }'
```

Expected response (202):
```json
{ "issue_ticket_id": "some-uuid", "status": "pending" }
```

The ticket is not yet in Firestore at this point — `create_issue_ticket_receiver` will process the Pub/Sub message and write it within a couple of seconds. Wait briefly before calling `get_issue_ticket`.

---

### Send a message

```bash
curl -X POST https://FUNCTION_URL/send_message \
  -H "x-api-key: YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "sender_id": "test-client-001",
    "issue_ticket_id": "paste-uuid-from-above",
    "message_text": "Hello, where is the worker?"
  }'
```

Expected response:
```json
{ "status": "sent" }
```

---

### Get a single issue ticket

```bash
curl "https://FUNCTION_URL/get_issue_ticket?id=paste-uuid-from-above" \
  -H "x-api-key: YOUR_API_KEY"
```

Expected response: full ticket document with a `messages` array.

---

### Get all issue tickets for a user

```bash
curl "https://FUNCTION_URL/get_issue_tickets?user_id=test-client-001" \
  -H "x-api-key: YOUR_API_KEY"
```

Expected response:
```json
{
  "issue_tickets": [
    {
      "issue_ticket_id": "...",
      "title": "Worker has not arrived",
      "booking_reference_code": "BK-2026-001",
      "status": "open"
    }
  ]
}
```

---

## Checking mock server output

When `create_issue_ticket_receiver` processes a new ticket, you will see the notification payload printed in the terminal running `server.py`:

```
notification received: {'event_type': 'NEW_MESSAGE_CONCERN', 'recipients': [...], 'payload': {...}}
```

When `send_message` runs, you will see:

```
notification received: {'event_type': 'NEW_MESSAGE_REPLY', 'recipients': [...], 'payload': {...}}
```

These confirm that the Pub/Sub flow is working end-to-end and the notification trigger calls are going through.

---

## Re-deploying after code changes

Just run `deploy.sh` again. It will only redeploy functions whose source files have changed.

```bash
GCP_PROJECT_ID=wcds-488704 GCP_REGION=europe-west1 module3/deploy.sh
```

---

## Test Execution

Real test run against `https://europe-west1-wcds-488704.cloudfunctions.net`.

### Create issue ticket

```bash
curl -X POST https://europe-west1-wcds-488704.cloudfunctions.net/create_issue_ticket \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30" \
  -H "Content-Type: application/json" \
  -d '{
    "booking_reference_code": "BK-2026-001",
    "title": "Worker has not arrived"
  }'
```

Output:
```json
{"issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e", "status": "pending"}```

### Send a message

```bash
curl -X POST https://europe-west1-wcds-488704.cloudfunctions.net/send_message \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30" \
  -H "Content-Type: application/json" \
  -d '{
    "sender_id": "test-client-001",
    "issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e",
    "message_text": "Hello, where is the worker?"
  }'
```

Output:
```json
{"status": "sent"}
```

### Get issue ticket

```bash
curl "https://europe-west1-wcds-488704.cloudfunctions.net/get_issue_ticket?id=816e03e2-868a-45c5-ad47-e0ffe1144f9e" \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30"
```

Output:
```json
{
    "title": "Worker has not arrived",
    "client_id": "test-client-001",
    "last_updated_at": "2026-02-28T19:25:34.444887+00:00",
    "status": "open",
    "booking_reference_code": "BK-2026-001",
    "operator_id": "test-operator-001",
    "created_at": "2026-02-28T19:21:26.568633+00:00",
    "participant_ids": [
        "test-client-001",
        "test-operator-001",
        "test-worker-001"
    ],
    "worker_id": "test-worker-001",
    "issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e",
    "messages": [
        {
            "message_id": "3U0pPGQUttOHI1mygmwX",
            "sender_id": "test-client-001",
            "message_text": "Hello, where is the worker?",
            "sent_at": "2026-02-28T19:25:34.444887+00:00"
        }
    ]
}
```

### Get all issue tickets

```bash
curl "https://europe-west1-wcds-488704.cloudfunctions.net/get_issue_tickets?user_id=test-client-001" \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30"
```

Output:
```json
{
    "issue_tickets": [
        {
            "issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e",
            "title": "Worker has not arrived",
            "booking_reference_code": "BK-2026-001",
            "status": "open"
        },
        {
            "issue_ticket_id": "6a75b013-df52-410d-b09f-0ba081afbbca",
            "title": "Worker has not arrived",
            "booking_reference_code": "BK-2026-001",
            "status": "open"
        }
    ]
}
```
