import json
import boto3
import hashlib
import datetime

dynamodb = boto3.resource("dynamodb")

users_table  = dynamodb.Table("WCDS_Users")
sq_table     = dynamodb.Table("WCDS_SecurityQuestions")
cipher_table = dynamodb.Table("WCDS_CaesarCipher")
auth_log     = dynamodb.Table("WCDS_AuthLog")


def lambda_handler(event, context):
    try:
        body = json.loads(event.get("body", "{}") or "{}")
    except Exception:
        body = {}

    user_id         = (body.get("user_id") or "").strip()
    security_answer = (body.get("security_answer") or "").strip()
    caesar_answer   = (body.get("caesar_answer") or "").strip()
    session_id      = (body.get("session_id") or "").strip()

    if not all([user_id, security_answer, caesar_answer, session_id]):
        return _resp(400, {"error": "user_id, security_answer, caesar_answer, session_id are all required"})

    now = datetime.datetime.utcnow().isoformat()

    # --- Validate security question answer ---
    sq_item = sq_table.get_item(Key={"userId": user_id}).get("Item")
    if not sq_item:
        return _resp(401, {"error": "Security question not found for this user"})

    sq_ok = _hash(security_answer.lower(), sq_item["salt"]) == sq_item["answerHash"]

    # --- Validate Caesar cipher answer ---
    cipher_item = cipher_table.get_item(Key={"userId": user_id, "sessionId": session_id}).get("Item")

    if not cipher_item:
        return _resp(400, {"error": "Caesar challenge session not found"})
    if int(datetime.datetime.utcnow().timestamp()) > int(cipher_item["expiryTimestamp"]):
        return _resp(400, {"error": "Caesar challenge has expired — please log in again"})

    caesar_ok = cipher_item["originalPhrase"].strip().upper() == caesar_answer.strip().upper()

    # Log the attempt
    status_str = "SUCCESS" if (sq_ok and caesar_ok) else "FAILURE"
    auth_log.put_item(Item={
        "userId":         user_id,
        "timestamp":      now,
        "authFactor":     "COMBINED",
        "status":         status_str,
        "sqVerified":     sq_ok,
        "caesarVerified": caesar_ok,
    })

    if not sq_ok or not caesar_ok:
        return _resp(401, {
            "status":      "failed",
            "security_ok": sq_ok,
            "caesar_ok":   caesar_ok,
            "error":       "One or more verification steps failed",
        })

    # Delete the cipher challenge on successful login
    cipher_table.delete_item(Key={"userId": user_id, "sessionId": session_id})

    # Fetch user info
    user = users_table.get_item(Key={"userId": user_id}).get("Item", {})
    role  = user.get("role", "CLIENT")
    email = user.get("email", "")

    return _resp(200, {
        "status":  "ok",
        "user_id": user_id,
        "email":   email,
        "role":    role,
    })


def _hash(value, salt):
    return hashlib.sha256((value + salt).encode()).hexdigest()


def _resp(status, body):
    return {
        "statusCode": status,
        "headers": {"Content-Type": "application/json", "Access-Control-Allow-Origin": "*"},
        "body": json.dumps(body),
    }
