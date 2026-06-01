import json
import logging
import os

import boto3
from botocore.exceptions import ClientError

logger = logging.getLogger()
logger.setLevel(logging.INFO)

sns = boto3.client("sns")
dynamodb = boto3.resource("dynamodb")

SNS_TOPIC_ARN = os.environ.get("SNS_TOPIC_ARN", "")
API_KEY = os.environ.get("WCDS_API_KEY", "")
USERS_TABLE = "WCDS_Users"

users_table = dynamodb.Table(USERS_TABLE)


def _lookup_email(user_id):
    try:
        item = users_table.get_item(Key={"userId": user_id}).get("Item")
        return (item or {}).get("email", "")
    except Exception as e:
        logger.warning("fn_notification_trigger dynamo lookup failed user_id=%s: %s", user_id, e)
        return ""


def lambda_handler(event, context):
    request_id = getattr(context, "aws_request_id", None) or "n/a"

    headers = event.get("headers") or {}
    api_key = headers.get("x-api-key") or headers.get("X-Api-Key", "")
    if api_key != API_KEY:
        logger.warning("fn_notification_trigger unauthorized request_id=%s", request_id)
        return response({"error": "Unauthorized"}, 401)

    try:
        body = json.loads(event.get("body") or "{}")
    except Exception as e:
        logger.warning("fn_notification_trigger invalid JSON body request_id=%s: %s", request_id, e)
        return response({"error": "Invalid JSON body"}, 400)

    event_type = (body.get("event_type") or "").strip()
    recipients = body.get("recipients") or []
    payload = body.get("payload") or {}

    if not event_type:
        logger.info("fn_notification_trigger validation fail request_id=%s: event_type required", request_id)
        return response({"error": "event_type is required"}, 400)
    if not recipients:
        logger.info("fn_notification_trigger validation fail request_id=%s: recipients required", request_id)
        return response({"error": "recipients is required"}, 400)

    if not (SNS_TOPIC_ARN or "").strip():
        logger.error("fn_notification_trigger SNS_TOPIC_ARN is empty request_id=%s", request_id)
        return response({"error": "Server misconfiguration"}, 500)

    title = payload.get("title", "")
    body_text = payload.get("body", "")
    metadata = payload.get("metadata", {})

    logger.info(
        "fn_notification_trigger start request_id=%s event_type=%s recipient_count=%s topic_configured=%s",
        request_id,
        event_type,
        len(recipients),
        bool(SNS_TOPIC_ARN),
    )

    published = 0
    for recipient in recipients:
        user_id = (recipient.get("user_id") or "").strip()
        if not user_id:
            logger.warning("fn_notification_trigger skip recipient without user_id request_id=%s", request_id)
            continue
        email = (recipient.get("email") or "").strip()
        if not email:
            email = _lookup_email(user_id)
            if email:
                logger.info(
                    "fn_notification_trigger resolved email from dynamo request_id=%s user_id=%s",
                    request_id,
                    user_id,
                )

        message_obj = {
            "event_type": event_type,
            "user_id": user_id,
            "email": email,
            "title": title,
            "body": body_text,
            "metadata": metadata,
        }

        try:
            out = sns.publish(
                TopicArn=SNS_TOPIC_ARN,
                Message=json.dumps(message_obj),
            )
            mid = (out or {}).get("MessageId")
            logger.info(
                "fn_notification_trigger SNS publish ok request_id=%s event_type=%s user_id=%s email=%s MessageId=%s",
                request_id,
                event_type,
                user_id,
                email or "(empty)",
                mid,
            )
            published += 1
        except ClientError as e:
            err = e.response.get("Error", {}) if e.response else {}
            logger.warning(
                "fn_notification_trigger SNS publish failed request_id=%s event_type=%s user_id=%s code=%s message=%s",
                request_id,
                event_type,
                user_id,
                err.get("Code"),
                err.get("Message"),
            )
        except Exception as e:
            logger.exception(
                "fn_notification_trigger SNS publish unexpected request_id=%s event_type=%s user_id=%s: %s",
                request_id,
                event_type,
                user_id,
                e,
            )

    logger.info(
        "fn_notification_trigger done request_id=%s event_type=%s published=%s",
        request_id,
        event_type,
        published,
    )
    return response({"status": "ok"}, 200)


def response(body, status_code):
    return {
        "statusCode": status_code,
        "headers": {
            "Content-Type": "application/json",
            "Access-Control-Allow-Origin": "*",
        },
        "body": json.dumps(body),
    }
