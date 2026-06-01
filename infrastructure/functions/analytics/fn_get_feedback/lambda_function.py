import json
import os
from decimal import Decimal

import boto3
from boto3.dynamodb.conditions import Key

dynamodb = boto3.resource("dynamodb")
feedback_table = dynamodb.Table(os.getenv("FEEDBACK_TABLE_NAME", "wcds-dev-feedback"))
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
        params = event.get("queryStringParameters") or {}
        service_type = (params.get("serviceType") or "").strip()
        limit = int(params.get("limit") or 100)
        limit = max(1, min(limit, 200))

        if service_type:
            result = feedback_table.query(
                IndexName="serviceType-index",
                KeyConditionExpression=Key("serviceType").eq(service_type),
                Limit=limit,
                ScanIndexForward=False,
            )
        else:
            result = feedback_table.scan(Limit=limit)

        items = result.get("Items", [])
        items.sort(key=lambda x: x.get("submittedAt", ""), reverse=True)

        total = len(items)
        avg_rating = round(sum(float(i.get("rating", 0)) for i in items) / total, 2) if total else 0
        sentiment_breakdown = {
            "POSITIVE": sum(1 for i in items if i.get("sentiment") == "POSITIVE"),
            "NEGATIVE": sum(1 for i in items if i.get("sentiment") == "NEGATIVE"),
            "NEUTRAL": sum(1 for i in items if i.get("sentiment") == "NEUTRAL"),
            "MIXED": sum(1 for i in items if i.get("sentiment") == "MIXED"),
        }

        return _response(
            200,
            {
                "feedback": items,
                "summary": {
                    "count": total,
                    "averageRating": avg_rating,
                    "sentimentBreakdown": sentiment_breakdown,
                },
            },
        )
    except Exception as exc:
        return _response(500, {"error": str(exc)})
