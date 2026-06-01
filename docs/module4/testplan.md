# Module 4 — Testplan

This testplan explains how to test the five Module 4 Lambda functions against AWS. `notification_trigger`, `get_notifications`, and `mark_read` are tested via the API Gateway HTTP endpoint. `email_sender` and `notification_save` are SQS-triggered and verified by checking SES delivery and DynamoDB writes after calling the trigger.

---

## How It Works

```
POST /notifications/trigger  →  notification_trigger Lambda
                                         ↓ publishes to SNS (one message per recipient)
                                    SNS topic
                                   /         \
                         SQS email-queue     SQS notification-queue
                               ↓                      ↓
                       email_sender Lambda    notification_save Lambda
                               ↓                      ↓
                          SES → email           DynamoDB write
```

---

## Prerequisites

- AWS CLI configured
 with credentials for the `wcds` project
- SES sender email verified in AWS SES (`aws ses verify-email-identity --email-address ...`)
- Recipient `email` addresses included in the trigger payload (no `WCDS_Users` table dependency)
- Module 4 fully deployed via `module4/deploy.sh`

---

## Step 1 — Set up .env.sh

```bash
cp module4/.env.sh.example module4/.env.sh
```

Edit `module4/.env.sh` with your values. Then deploy:

```bash
chmod +x module4/deploy.sh
AWS_ACCOUNT_ID=123456789012 AWS_REGION=us-east-1 module4/deploy.sh
```

The script prints the API Gateway endpoint URL at the end:
```
[apigw] API endpoint: https://{api-id}.execute-api.us-east-1.amazonaws.com
```

Copy that base URL — it is used in all curl commands below as `API_URL`.

---

## Step 2 — Test the trigger endpoint

Replace `YOUR_API_KEY` and `API_URL` accordingly.

### Trigger a notification (one recipient)

```bash
curl -X POST ${API_URL}/notifications/trigger \
  -H "x-api-key: YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "event_type": "BOOKING_CREATED",
    "recipients": [
      { "user_id": "test-user-001", "email": "testuser@example.com" }
    ],
    "payload": {
      "title": "New booking request",
      "body": "Your booking BK-2026-001 has been received.",
      "metadata": { "booking_reference_code": "BK-2026-001" }
    }
  }'
```

```bash
curl -X POST https://dd7r9ewq96.execute-api.us-east-1.amazonaws.com/notifications/trigger \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30" \
  -H "Content-Type: application/json" \
  -d '{
    "event_type": "BOOKING_CREATED",
    "recipients": [
      { "user_id": "vpk2000", "email": "lordvishwa123@gmail.com" }
    ],
    "payload": {
      "title": "New booking request cancelled",
      "body": "Your booking BK-2026-001 has been cancelled.",
      "metadata": { "booking_reference_code": "BK-2026-001" }
    }
  }'
```

Expected response (200):
```json
{ "status": "ok" }
```

The trigger returns immediately. SNS delivers to both SQS queues asynchronously — `email_sender` and `notification_save` will process within a few seconds.

### Trigger with multiple recipients

```bash
curl -X POST ${API_URL}/notifications/trigger \
  -H "x-api-key: YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "event_type": "WORKER_ASSIGNED",
    "recipients": [
      { "user_id": "test-user-001", "email": "testuser@example.com" },
      { "user_id": "test-operator-001", "email": "testoperator@example.com" }
    ],
    "payload": {
      "title": "Worker assigned",
      "body": "A worker has been assigned to your booking BK-2026-001.",
      "metadata": { "booking_reference_code": "BK-2026-001" }
    }
  }'
```

```bash
curl -X POST https://dd7r9ewq96.execute-api.us-east-1.amazonaws.com/notifications/trigger \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30" \
  -H "Content-Type: application/json" \
  -d '{
    "event_type": "BOOKING_CREATED",
    "recipients": [
      { "user_id": "vpk2000", "email": "lordvishwa123@gmail.com" },
      { "user_id": "operator_001", "email": "ns595859@dal.ca"}
    ],
    "payload": {
      "title": "New booking request cancelled",
      "body": "Your booking BK-2026-001 has been cancelled.",
      "metadata": { "booking_reference_code": "BK-2026-001" }
    }
  }'

```

This publishes two SNS messages — one per recipient. Two rows should appear in `wcds_notifications` and two emails should be sent.

---

## Step 3 — Verify notification was saved

```bash
curl "${API_URL}/notifications?user_id=test-user-001" \
  -H "x-api-key: YOUR_API_KEY"
```

```bash
curl "https://dd7r9ewq96.execute-api.us-east-1.amazonaws.com/notifications?user_id=operator_001" \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30"
```

```json
{
    "notifications": [
        {
            "metadata": {
                "booking_reference_code": "BK-2026-001"
            },
            "event_type": "BOOKING_CREATED",
            "user_id": "operator_001",
            "created_at": "2026-03-11T03:09:33.315470+00:00",
            "is_read": false,
            "title": "New booking request cancelled",
            "body": "Your booking BK-2026-001 has been cancelled.",
            "notification_id": "dfbbad48-e3d0-472d-a739-06345e1048f5"
        },
        {
            "metadata": {
                "booking_reference_code": "BK-2026-001"
            },
            "event_type": "BOOKING_CREATED",
            "user_id": "operator_001",
            "created_at": "2026-03-11T03:07:40.687125+00:00",
            "is_read": false,
            "title": "New booking request cancelled",
            "body": "Your booking BK-2026-001 has been cancelled.",
            "notification_id": "b312ac87-d07b-4253-b988-fc3c722934e1"
        }
    ]
}```

Expected response:
```json
{
  "notifications": [
    {
      "user_id": "test-user-001",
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

The notification should appear with `is_read: false`. Results are sorted newest first.

---

## Step 4 — Mark a notification as read

Take a `notification_id` from the previous response and run:

```bash
curl -X PATCH "${API_URL}/notifications/{notification_id}/read?user_id=test-user-001" \
  -H "x-api-key: YOUR_API_KEY"
```

```bash
curl -X PATCH "https://dd7r9ewq96.execute-api.us-east-1.amazonaws.com/notifications/dfbbad48-e3d0-472d-a739-06345e1048f5/read?user_id=operator_001" \
  -H "x-api-key: d90bba7754b72bc1a99020f81b1d973aea23feec17ef8fc5b3afd6919bd6db30"
```

Expected response:
```json
{ "status": "updated" }
```

Re-run the get request from Step 3 and confirm `is_read` is now `true`.

---

## Step 5 — Verify email delivery

Check the inbox of the email address passed for `test-user-001` in the trigger payload (`testuser@example.com`). The email should arrive from the `SES_SENDER_EMAIL` address with the subject and body from the trigger payload.

If no email arrives, check Lambda CloudWatch logs:

```bash
aws logs tail /aws/lambda/email_sender --follow --region us-east-1
```

---

## Step 6 — Verify DynamoDB directly

```bash
aws dynamodb query \
  --table-name wcds_notifications \
  --key-condition-expression "user_id = :uid" \
  --expression-attribute-values '{":uid": {"S": "test-user-001"}}' \
  --region us-east-1
```

---

## Checking Lambda logs

```bash
# Trigger Lambda
aws logs tail /aws/lambda/notification_trigger --follow --region us-east-1

# Email sender
aws logs tail /aws/lambda/email_sender --follow --region us-east-1

# Notification backend
aws logs tail /aws/lambda/notification_save --follow --region us-east-1
```

---

## Re-deploying after code changes

```bash
AWS_ACCOUNT_ID=123456789012 AWS_REGION=us-east-1 module4/deploy.sh
```

The script only redeploys functions whose source files have changed.
