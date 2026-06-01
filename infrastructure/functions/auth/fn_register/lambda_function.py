import json
import logging
import boto3
import hashlib
import os
import re
import datetime

from botocore.exceptions import ClientError

logger = logging.getLogger()
logger.setLevel(logging.INFO)

dynamodb = boto3.resource("dynamodb")
cognito  = boto3.client("cognito-idp", region_name=os.environ.get("AWS_REGION", "us-east-1"))
ses      = boto3.client("ses", region_name=os.environ.get("AWS_REGION", "us-east-1"))

users_table = dynamodb.Table("WCDS_Users")
sq_table    = dynamodb.Table("WCDS_SecurityQuestions")

USER_POOL_ID = os.environ.get("COGNITO_USER_POOL_ID", "")


def lambda_handler(event, context):
    request_id = getattr(context, "aws_request_id", None) or "n/a"

    try:
        body = json.loads(event.get("body", "{}") or "{}")
    except Exception:
        body = {}
        logger.warning("fn_register invalid JSON body request_id=%s", request_id)

    user_id   = (body.get("user_id") or "").strip()
    email     = (body.get("email") or "").strip()
    password  = body.get("password", "")
    role      = (body.get("role") or "CLIENT").strip().upper()
    question  = (body.get("security_question") or "").strip()
    answer    = (body.get("security_answer") or "").strip()
    shift     = body.get("caesar_shift")

    # Validate required fields
    if not all([user_id, email, password, question, answer, shift is not None]):
        logger.info(
            "fn_register validation failed (missing fields) request_id=%s user_id=%s has_email=%s",
            request_id,
            user_id or "(empty)",
            bool(email),
        )
        return _resp(400, {"error": "All fields are required: user_id, email, password, security_question, security_answer, caesar_shift"})

    if not re.match(r'^[a-zA-Z0-9]+$', user_id):
        return _resp(400, {"error": "user_id must be alphanumeric only"})

    if role not in ("CLIENT", "OPERATOR", "WORKER"):
        return _resp(400, {"error": "role must be CLIENT, OPERATOR, or WORKER"})

    logger.info(
        "fn_register start request_id=%s user_id=%s email=%s role=%s aws_region=%s",
        request_id,
        user_id,
        email,
        role,
        os.environ.get("AWS_REGION", ""),
    )

    try:
        shift = int(shift)
        if not 1 <= shift <= 25:
            raise ValueError()
    except (ValueError, TypeError):
        return _resp(400, {"error": "caesar_shift must be an integer between 1 and 25"})

    # Check user_id uniqueness
    existing = users_table.get_item(Key={"userId": user_id}).get("Item")
    if existing:
        return _resp(409, {"error": "user_id already taken"})

    # Create Cognito user (email as username, permanent password, no verification email)
    try:
        cognito.admin_create_user(
            UserPoolId=USER_POOL_ID,
            Username=email,
            TemporaryPassword=password,
            MessageAction="SUPPRESS",
            UserAttributes=[
                {"Name": "email",              "Value": email},
                {"Name": "email_verified",     "Value": "true"},
                {"Name": "custom:userType",    "Value": role},
            ],
        )
        cognito.admin_set_user_password(
            UserPoolId=USER_POOL_ID,
            Username=email,
            Password=password,
            Permanent=True,
        )
    except cognito.exceptions.UsernameExistsException:
        logger.info("fn_register cognito username exists request_id=%s email=%s", request_id, email)
        return _resp(409, {"error": "Email already registered"})
    except Exception as e:
        logger.exception("fn_register cognito error request_id=%s email=%s: %s", request_id, email, e)
        return _resp(500, {"error": f"Cognito error: {str(e)}"})

    now = datetime.datetime.utcnow().isoformat()

    # Save user record (includes caesar_shift)
    users_table.put_item(Item={
        "userId":      user_id,
        "email":       email,
        "role":        role,
        "caesarShift": shift,
        "createdAt":   now,
        "updatedAt":   now,
    })

    # Save security question (answer is hashed + salted)
    salt = os.urandom(16).hex()
    sq_table.put_item(Item={
        "userId":     user_id,
        "question":   question,
        "answerHash": _hash(answer.strip().lower(), salt),
        "salt":       salt,
        "createdAt":  now,
    })

    # Verify signup address in SES (required for sending to this recipient, e.g. sandbox)
    try:
        ses.verify_email_identity(EmailAddress=email)
        logger.info(
            "fn_register SES verify_email_identity ok request_id=%s email=%s (check inbox/spam for AWS verification)",
            request_id,
            email,
        )
    except ClientError as e:
        err = e.response.get("Error", {}) if e.response else {}
        logger.warning(
            "fn_register SES verify_email_identity failed request_id=%s email=%s code=%s message=%s",
            request_id,
            email,
            err.get("Code"),
            err.get("Message"),
        )
    except Exception as e:
        logger.exception(
            "fn_register SES verify_email_identity unexpected request_id=%s email=%s: %s",
            request_id,
            email,
            e,
        )

    sender = (os.environ.get("SES_SENDER_EMAIL") or "").strip()
    if not sender:
        logger.error(
            "fn_register SES_SENDER_EMAIL is empty; welcome email will not be sent request_id=%s email=%s",
            request_id,
            email,
        )

    # Send welcome email
    try:
        plain = (
            f"Hi {user_id},\n\n"
            f"Welcome to WinterCloud Dispatch System! Your account has been created successfully.\n\n"
            f"Account details:\n"
            f"  User ID : {user_id}\n"
            f"  Email   : {email}\n"
            f"  Role    : {role}\n\n"
            f"You can now log in and start using the platform.\n\n"
            f"The WCDS Team"
        )
        html = f"""<!DOCTYPE html>
<html lang="en">
<head><meta charset="UTF-8"></head>
<body style="margin:0;padding:0;background:#f1f5f9;font-family:'Segoe UI',Arial,sans-serif">
  <table width="100%" cellpadding="0" cellspacing="0" style="background:#f1f5f9;padding:40px 16px">
    <tr><td align="center">
      <table width="560" cellpadding="0" cellspacing="0" style="background:#ffffff;border-radius:12px;overflow:hidden;box-shadow:0 2px 8px rgba(0,0,0,0.08)">
        <tr>
          <td style="background:#1e3a5f;padding:28px 36px">
            <p style="margin:0;color:#93c5fd;font-size:12px;letter-spacing:1.5px;text-transform:uppercase">WinterCloud Dispatch</p>
            <h1 style="margin:6px 0 0;color:#ffffff;font-size:22px;font-weight:700">Welcome aboard, {user_id}!</h1>
          </td>
        </tr>
        <tr>
          <td style="padding:32px 36px">
            <p style="margin:0 0 20px;color:#334155;font-size:15px;line-height:1.6">
              Your account has been created successfully. Here are your account details:
            </p>
            <table style="width:100%;border-collapse:collapse">
              <tr>
                <td style="padding:6px 0;color:#64748b;font-size:13px;width:160px">User ID</td>
                <td style="padding:6px 0;color:#0f172a;font-size:13px;font-weight:600">{user_id}</td>
              </tr>
              <tr>
                <td style="padding:6px 0;color:#64748b;font-size:13px">Email</td>
                <td style="padding:6px 0;color:#0f172a;font-size:13px;font-weight:600">{email}</td>
              </tr>
              <tr>
                <td style="padding:6px 0;color:#64748b;font-size:13px">Role</td>
                <td style="padding:6px 0;color:#0f172a;font-size:13px;font-weight:600">{role}</td>
              </tr>
            </table>
            <p style="margin:24px 0 0;color:#334155;font-size:14px;line-height:1.6">
              You can now log in to the platform and start managing your snow dispatch operations.
            </p>
          </td>
        </tr>
        <tr>
          <td style="background:#f8fafc;padding:20px 36px;border-top:1px solid #e2e8f0">
            <p style="margin:0;color:#94a3b8;font-size:12px">Please do not reply to this email.</p>
          </td>
        </tr>
      </table>
    </td></tr>
  </table>
</body>
</html>"""
        if not sender:
            raise ValueError("SES_SENDER_EMAIL not configured")

        out = ses.send_email(
            Source=sender,
            Destination={"ToAddresses": [email]},
            Message={
                "Subject": {"Data": "Welcome to WinterCloud Dispatch System"},
                "Body": {"Text": {"Data": plain}, "Html": {"Data": html}},
            },
        )
        mid = (out or {}).get("MessageId")
        logger.info(
            "fn_register SES send_email ok request_id=%s to=%s from=%s MessageId=%s",
            request_id,
            email,
            sender,
            mid,
        )
    except ClientError as e:
        err = e.response.get("Error", {}) if e.response else {}
        logger.warning(
            "fn_register SES send_email failed request_id=%s to=%s from=%s code=%s message=%s",
            request_id,
            email,
            sender or "(unset)",
            err.get("Code"),
            err.get("Message"),
        )
    except ValueError as e:
        logger.warning("fn_register welcome email skipped request_id=%s: %s", request_id, e)
    except Exception as e:
        logger.exception("fn_register SES send_email unexpected request_id=%s email=%s: %s", request_id, email, e)

    logger.info("fn_register success request_id=%s user_id=%s email=%s", request_id, user_id, email)
    return _resp(201, {"user_id": user_id, "role": role})


def _hash(value, salt):
    return hashlib.sha256((value + salt).encode()).hexdigest()


def _resp(status, body):
    return {
        "statusCode": status,
        "headers": {"Content-Type": "application/json", "Access-Control-Allow-Origin": "*"},
        "body": json.dumps(body),
    }
