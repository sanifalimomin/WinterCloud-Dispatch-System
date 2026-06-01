import json
import os
import uuid
from datetime import datetime, timedelta, timezone

import boto3

dynamodb = boto3.resource("dynamodb")

NOTIFICATIONS_TABLE = os.environ.get("NOTIFICATIONS_TABLE", "wcds_notifications")


def lambda_handler(event, context):
    for record in event["Records"]:
        # SQS message body contains the SNS envelope
        sqs_body = json.loads(record["body"])
        msg = json.loads(sqs_body["Message"])

        user_id = msg.get("user_id", "")
        event_type = msg.get("event_type", "")
        title = msg.get("title", "")
        body_text = msg.get("body", "")
        metadata = msg.get("metadata", {})

        if not user_id:
            print(f"[notification_backend] missing user_id, skipping")
            continue

        now = datetime.now(timezone.utc)
        notification_id = str(uuid.uuid4())

        table = dynamodb.Table(NOTIFICATIONS_TABLE)
        table.put_item(Item={
            "user_id": user_id,
            "notification_id": notification_id,
            "event_type": event_type,
            "title": title,
            "body": body_text,
            "metadata": metadata,
            "is_read": False,
            "created_at": now.isoformat(),
        })

        print(f"[notification_backend] saved notification {notification_id} for user {user_id}")
