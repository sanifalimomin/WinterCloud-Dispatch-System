import json
import os
from datetime import datetime, timezone

import boto3

dynamodb = boto3.resource("dynamodb")
user_stats_table = dynamodb.Table(os.getenv("USER_STATS_TABLE_NAME", "wcds-dev-user-stats"))
wcds_api_key = os.getenv("WCDS_API_KEY", "")


def _response(status_code, body):
    return {
        "statusCode": status_code,
        "headers": {
            "Access-Control-Allow-Origin": "*",
            "Access-Control-Allow-Headers": "Content-Type,x-api-key,Authorization",
            "Access-Control-Allow-Methods": "OPTIONS,POST",
            "Content-Type": "application/json",
        },
        "body": json.dumps(body),
    }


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
        body = json.loads(event.get("body") or "{}")
        user_id = str(body.get("userId", "")).strip()
        user_type = str(body.get("userType", "")).strip()
        email = str(body.get("email", "")).strip()

        if not user_id:
            return _response(400, {"error": "userId is required"})

        now_iso = datetime.now(timezone.utc).isoformat()
        user_stats_table.update_item(
            Key={"userId": user_id},
            UpdateExpression=(
                "SET lastLoginDate = :lastLoginDate, "
                "userType = :userType, "
                "email = :email "
                "ADD loginCount :loginIncrement"
            ),
            ExpressionAttributeValues={
                ":lastLoginDate": now_iso,
                ":userType": user_type or "UNKNOWN",
                ":email": email or "",
                ":loginIncrement": 1,
            },
        )

        return _response(200, {"status": "updated", "userId": user_id, "lastLoginDate": now_iso})
    except Exception as exc:
        return _response(500, {"error": str(exc)})
