import json
import os
from decimal import Decimal
from datetime import datetime, timedelta, timezone

import boto3

dynamodb = boto3.resource("dynamodb")
feedback_table = dynamodb.Table(os.getenv("FEEDBACK_TABLE_NAME", "wcds-dev-feedback"))
user_stats_table = dynamodb.Table(os.getenv("USER_STATS_TABLE_NAME", "wcds-dev-user-stats"))
wcds_api_key = os.getenv("WCDS_API_KEY", "")


def _response(status_code, body):
    return {
        "statusCode": status_code,
        "headers": {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Headers": "Content-Type,x-api-key,Authorization",
            "Access-Control-Allow-Methods": "OPTIONS,GET",
            "Content-Type": "application/json",
        },
        "body": json.dumps(body, default=_json_default),
    }


def _json_default(value):
    if isinstance(value, Decimal):
        number = float(value)
        return int(number) if number.is_integer() else number
    raise TypeError(f"Type not serializable: {type(value)}")


def _check_api_key(event):
    headers = event.get("headers") or {}
    incoming = headers.get("x-api-key") or headers.get("X-Api-Key")
    return bool(wcds_api_key) and incoming == wcds_api_key


def lambda_handler(event, context):
    if event.get("requestContext", {}).get("http", {}).get("method") == "OPTIONS":
        return _response(200, {"status": "ok"})

    if not _check_api_key(event):
        return _response(401, {"error": "Unauthorized"})

    try:
        feedback_items = feedback_table.scan().get("Items", [])
        user_stats_items = user_stats_table.scan().get("Items", [])

        total_feedback = len(feedback_items)
        avg_rating = (
            round(sum(float(i.get("rating", 0)) for i in feedback_items) / total_feedback, 2)
            if total_feedback
            else 0
        )

        sentiment_counts = {
            "POSITIVE": sum(1 for i in feedback_items if i.get("sentiment") == "POSITIVE"),
            "NEGATIVE": sum(1 for i in feedback_items if i.get("sentiment") == "NEGATIVE"),
            "NEUTRAL": sum(1 for i in feedback_items if i.get("sentiment") == "NEUTRAL"),
            "MIXED": sum(1 for i in feedback_items if i.get("sentiment") == "MIXED"),
        }

        now = datetime.now(timezone.utc)
        last_7_days = now - timedelta(days=7)
        recent_logins = 0
        total_logins = 0
        for item in user_stats_items:
            login_count = int(item.get("loginCount", 0))
            total_logins += login_count
            last_login = item.get("lastLoginDate")
            if last_login:
                try:
                    when = datetime.fromisoformat(last_login.replace("Z", "+00:00"))
                    if when >= last_7_days:
                        recent_logins += 1
                except Exception:
                    pass

        return _response(
            200,
            {
                "feedback": {
                    "count": total_feedback,
                    "averageRating": avg_rating,
                    "sentiments": sentiment_counts,
                },
                "users": {
                    "trackedUsers": len(user_stats_items),
                    "totalLogins": total_logins,
                    "activeUsersLast7Days": recent_logins,
                },
            },
        )
    except Exception as exc:
        return _response(500, {"error": str(exc)})
