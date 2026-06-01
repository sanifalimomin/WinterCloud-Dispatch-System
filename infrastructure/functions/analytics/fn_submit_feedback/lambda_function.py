import json
import os
import uuid
from datetime import datetime, timezone
from decimal import Decimal
from urllib import request

import boto3

dynamodb = boto3.resource("dynamodb")
comprehend = boto3.client("comprehend", region_name=os.getenv("AWS_REGION_NAME", "us-east-1"))

feedback_table = dynamodb.Table(os.getenv("FEEDBACK_TABLE_NAME", "wcds-dev-feedback"))
wcds_api_key = os.getenv("WCDS_API_KEY", "")
notification_trigger_url = os.getenv("NOTIFICATION_TRIGGER_URL", "")


def _response(status_code, body):
    return {
        "statusCode": status_code,
        "headers": {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Headers": "Content-Type,x-api-key,Authorization",
            "Access-Control-Allow-Methods": "OPTIONS,POST",
            "Content-Type": "application/json",
        },
        "body": json.dumps(body, default=_json_default),
    }


def _json_default(value):
    if isinstance(value, Decimal):
        return float(value)
    raise TypeError(f"Type not serializable: {type(value)}")


def _check_api_key(event):
    headers = event.get("headers") or {}
    incoming = headers.get("x-api-key") or headers.get("X-Api-Key")
    return bool(wcds_api_key) and incoming == wcds_api_key


def _detect_sentiment(text):
    if not text or not text.strip():
        return "NEUTRAL", {}
    result = comprehend.detect_sentiment(Text=text[:5000], LanguageCode="en")
    return result.get("Sentiment", "NEUTRAL"), result.get("SentimentScore", {})


def _trigger_notification(feedback, rating):
    if not notification_trigger_url:
        return

    recipients = []
    operator_id = feedback.get("operatorId")
    worker_id = feedback.get("workerId")
    if operator_id:
        recipients.append({"user_id": operator_id})
    if worker_id:
        recipients.append({"user_id": worker_id})

    if not recipients:
        return

    payload = {
        "event_type": "FEEDBACK_RECEIVED",
        "recipients": recipients,
        "payload": {
            "title": "New Feedback Received",
            "body": f"A client has submitted {rating}/5 feedback.",
            "metadata": {
                "feedback_id": feedback["feedbackId"],
                "booking_reference_code": feedback.get("bookingReferenceCode", ""),
                "rating": rating,
            },
        },
    }

    req = request.Request(
        notification_trigger_url,
        data=json.dumps(payload).encode("utf-8"),
        headers={
            "Content-Type": "application/json",
            "x-api-key": wcds_api_key,
        },
        method="POST",
    )
    try:
        request.urlopen(req, timeout=5)
    except Exception:
        # Keep feedback write successful even if notification fanout fails.
        pass


def lambda_handler(event, context):
    if event.get("requestContext", {}).get("http", {}).get("method") == "OPTIONS":
        return _response(200, {"status": "ok"})

    if not _check_api_key(event):
        return _response(401, {"error": "Unauthorized"})

    try:
        body = json.loads(event.get("body") or "{}")
        rating = int(body.get("rating", 0))
        comment = str(body.get("comment", "")).strip()
        service_type = str(body.get("serviceType", "")).strip()
        user_id = str(body.get("userId", "")).strip()

        if not user_id or not service_type or rating < 1 or rating > 5 or not comment:
            return _response(400, {"error": "Invalid request payload"})

        sentiment, score = _detect_sentiment(comment)
        now_iso = datetime.now(timezone.utc).isoformat()

        item = {
            "feedbackId": str(uuid.uuid4()),
            "userId": user_id,
            "userEmail": body.get("userEmail"),
            "bookingReferenceCode": body.get("bookingReferenceCode"),
            "serviceType": service_type,
            "rating": rating,
            "comment": comment,
            "sentiment": sentiment,
            "sentimentScorePositive": Decimal(str(score.get("Positive", 0.0))),
            "sentimentScoreNegative": Decimal(str(score.get("Negative", 0.0))),
            "sentimentScoreNeutral": Decimal(str(score.get("Neutral", 0.0))),
            "sentimentScoreMixed": Decimal(str(score.get("Mixed", 0.0))),
            "submittedAt": now_iso,
            "operatorId": body.get("operatorId"),
            "workerId": body.get("workerId"),
        }

        feedback_table.put_item(Item=item)
        _trigger_notification(item, rating)

        return _response(
            201,
            {
                "feedbackId": item["feedbackId"],
                "sentiment": item["sentiment"],
                "submittedAt": item["submittedAt"],
            },
        )
    except Exception as exc:
        return _response(500, {"error": str(exc)})
