import json
import os

import boto3

dynamodb = boto3.resource("dynamodb")

NOTIFICATIONS_TABLE = os.environ.get("NOTIFICATIONS_TABLE", "wcds_notifications")
API_KEY = os.environ.get("WCDS_API_KEY", "")


def lambda_handler(event, context):
    headers = event.get("headers") or {}
    api_key = headers.get("x-api-key") or headers.get("X-Api-Key", "")
    if api_key != API_KEY:
        return response({"error": "Unauthorized"}, 401)

    params = event.get("queryStringParameters") or {}
    user_id = (params.get("user_id") or "").strip()

    path_params = event.get("pathParameters") or {}
    notification_id = (path_params.get("id") or "").strip()

    if not user_id:
        return response({"error": "user_id is required"}, 400)
    if not notification_id:
        return response({"error": "notification id is required"}, 400)

    table = dynamodb.Table(NOTIFICATIONS_TABLE)
    try:
        table.update_item(
            Key={"user_id": user_id, "notification_id": notification_id},
            UpdateExpression="SET is_read = :val",
            ExpressionAttributeValues={":val": True},
            ConditionExpression="attribute_exists(notification_id)",
        )
    except dynamodb.meta.client.exceptions.ConditionalCheckFailedException:
        return response({"error": "notification not found"}, 404)

    return response({"status": "updated"}, 200)


def response(body, status_code):
    return {
        "statusCode": status_code,
        "headers": {
            "Content-Type": "application/json",
            "Access-Control-Allow-Origin": "*",
        },
        "body": json.dumps(body),
    }
