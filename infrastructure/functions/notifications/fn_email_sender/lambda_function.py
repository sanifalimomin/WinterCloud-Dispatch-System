import json
import logging
import os

import boto3
from botocore.exceptions import ClientError

logger = logging.getLogger()
logger.setLevel(logging.INFO)

ses = boto3.client("ses")

SES_SENDER_EMAIL = os.environ.get("SES_SENDER_EMAIL", "")

# ── HTML template ─────────────────────────────────────────────────────────────

def _html(title, body_text, details: list[tuple[str, str]]) -> str:
    """Build a clean HTML email. details = [(label, value), ...]"""
    rows = "".join(
        f"""<tr>
              <td style="padding:6px 0;color:#64748b;font-size:13px;width:160px;vertical-align:top">{label}</td>
              <td style="padding:6px 0;color:#0f172a;font-size:13px;font-weight:600">{value}</td>
            </tr>"""
        for label, value in details
    )
    details_block = (
        f"""<table style="width:100%;border-collapse:collapse;margin-top:16px">{rows}</table>"""
        if details else ""
    )
    return f"""<!DOCTYPE html>
<html lang="en">
<head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
<body style="margin:0;padding:0;background:#f1f5f9;font-family:'Segoe UI',Arial,sans-serif">
  <table width="100%" cellpadding="0" cellspacing="0" style="background:#f1f5f9;padding:40px 16px">
    <tr><td align="center">
      <table width="560" cellpadding="0" cellspacing="0" style="background:#ffffff;border-radius:12px;overflow:hidden;box-shadow:0 2px 8px rgba(0,0,0,0.08)">
        <!-- Header -->
        <tr>
          <td style="background:#1e3a5f;padding:28px 36px">
            <p style="margin:0;color:#93c5fd;font-size:12px;letter-spacing:1.5px;text-transform:uppercase">WinterCloud Dispatch</p>
            <h1 style="margin:6px 0 0;color:#ffffff;font-size:22px;font-weight:700">{title}</h1>
          </td>
        </tr>
        <!-- Body -->
        <tr>
          <td style="padding:32px 36px">
            <p style="margin:0 0 8px;color:#334155;font-size:15px;line-height:1.6">{body_text}</p>
            {details_block}
          </td>
        </tr>
        <!-- Footer -->
        <tr>
          <td style="background:#f8fafc;padding:20px 36px;border-top:1px solid #e2e8f0">
            <p style="margin:0;color:#94a3b8;font-size:12px">
              You're receiving this because you have an account with WinterCloud Dispatch System.
              Please do not reply to this email.
            </p>
          </td>
        </tr>
      </table>
    </td></tr>
  </table>
</body>
</html>"""


# ── Per-event detail builders ─────────────────────────────────────────────────

def _details_for(event_type: str, title: str, body_text: str, metadata: dict) -> tuple[str, str, list]:
    """Returns (subject, plain_body, detail_rows) for a given event."""
    brc = metadata.get("booking_reference_code", "")
    tid = metadata.get("issue_ticket_id", "")
    fid = metadata.get("feedback_id", "")
    status = metadata.get("status", "")
    reason = metadata.get("reason", "")
    msg_text = metadata.get("message_text", "")
    ticket_title = metadata.get("ticket_title", title)

    if event_type == "BOOKING_CREATED":
        service = metadata.get("service_access_code", brc)
        return (
            f"Booking Confirmed — {brc}",
            body_text,
            [("Booking Reference", brc), ("Service", service), ("Status", "PENDING — awaiting operator review")],
        )

    if event_type == "BOOKING_ACCEPTED":
        rows = [("Booking Reference", brc), ("Status", "ACCEPTED")]
        additional_notes = metadata.get("additional_notes", "")
        if additional_notes:
            rows.append(("Additional Notes", additional_notes))
        return (
            f"Booking Accepted — {brc}",
            "Great news! Your booking has been accepted by the operator.",
            rows,
        )

    if event_type == "BOOKING_REJECTED":
        rows = [("Booking Reference", brc), ("Status", "REJECTED")]
        additional_notes = metadata.get("additional_notes", "")
        if additional_notes:
            rows.append(("Additional Notes", additional_notes))
        return (f"Booking Rejected — {brc}", body_text, rows)

    if event_type == "BOOKING_CANCELLED":
        return (
            f"Booking Cancelled — {brc}",
            "Your booking has been cancelled and removed from the system.",
            [("Booking Reference", brc), ("Status", "CANCELLED")],
        )

    if event_type == "IN_PROGRESS":
        rows = [("Booking Reference", brc), ("Status", "IN_PROGRESS")]
        note_text = metadata.get("note_text", "")
        if note_text:
            rows.append(("Notes", note_text))
        return (
            f"Service In Progress — {brc}",
            "Your service is now in progress.",
            rows,
        )

    if event_type == "COMPLETED":
        rows = [("Booking Reference", brc), ("Status", "COMPLETED")]
        completion_time = metadata.get("completion_time", "")
        if completion_time:
            rows.append(("Completion Time", completion_time))
        note_text = metadata.get("note_text", "")
        if note_text:
            rows.append(("Notes", note_text))
        return (
            f"Service Completed — {brc}",
            "Your service has been completed. We hope everything went smoothly!",
            rows,
        )

    if event_type == "UNABLE_TO_COMPLETE":
        rows = [("Booking Reference", brc), ("Status", "UNABLE TO COMPLETE")]
        note_text = metadata.get("note_text", "")
        if note_text:
            rows.append(("Notes", note_text))
        return (
            f"Service Unable to Complete — {brc}",
            "Unfortunately, the operator was unable to complete your service.",
            rows,
        )

    if event_type in ("NEW_MESSAGE_ISSUE", "NEW_MESSAGE_REPLY"):
        rows = [("Issue Ticket", tid or "—"), ("Booking Reference", brc)]
        if ticket_title and ticket_title != title:
            rows.insert(0, ("Subject", ticket_title))
        if msg_text:
            rows.append(("Message", msg_text))
        verb = "opened" if event_type == "NEW_MESSAGE_ISSUE" else "replied to"
        return (
            f"New message on issue ticket{' — ' + tid if tid else ''}",
            f"A participant has {verb} an issue ticket on booking {brc}.",
            rows,
        )

    if event_type == "FEEDBACK_RECEIVED":
        rating = metadata.get("rating", "")
        comment = metadata.get("comment", "")
        rows = [("Booking Reference", brc), ("Rating", f"{rating}/5" if rating else "—")]
        if comment:
            rows.append(("Comment", comment))
        rows.append(("Feedback ID", fid))
        return (
            f"New Feedback Received — {brc}",
            "A client has submitted feedback for a completed service.",
            rows,
        )

    if status:
        return (
            f"Booking Status Update — {brc}",
            body_text,
            [("Booking Reference", brc), ("New Status", status)],
        )

    # Fallback
    rows = []
    if brc:
        rows.append(("Booking Reference", brc))
    if tid:
        rows.append(("Issue Ticket", tid))
    return title, body_text, rows


# ── Handler ───────────────────────────────────────────────────────────────────

def lambda_handler(event, context):
    request_id = getattr(context, "aws_request_id", None) or "n/a"

    if not (SES_SENDER_EMAIL or "").strip():
        logger.error(
            "fn_email_sender SES_SENDER_EMAIL is empty; cannot send mail request_id=%s",
            request_id,
        )

    records = event.get("Records") or []
    if not records:
        logger.warning("fn_email_sender no Records in event request_id=%s", request_id)
    logger.info("fn_email_sender start request_id=%s record_count=%s", request_id, len(records))

    for record in records:
        sqs_msg_id = record.get("messageId", "n/a")
        try:
            sqs_body = json.loads(record["body"])
            msg = json.loads(sqs_body["Message"])
        except Exception as e:
            logger.exception(
                "fn_email_sender bad SQS/SNS payload request_id=%s sqs_message_id=%s: %s",
                request_id,
                sqs_msg_id,
                e,
            )
            continue

        email = msg.get("email", "")
        event_type = msg.get("event_type", "")
        user_id = msg.get("user_id", "")
        raw_title = msg.get("title", "Notification")
        raw_body = msg.get("body", "")
        metadata = msg.get("metadata", {})

        if not email:
            logger.warning(
                "fn_email_sender skip missing email request_id=%s sqs_message_id=%s event_type=%s user_id=%s",
                request_id,
                sqs_msg_id,
                event_type,
                user_id or "(none)",
            )
            continue

        subject, plain, details = _details_for(event_type, raw_title, raw_body, metadata)
        html_body = _html(raw_title, plain, details)

        sender = (SES_SENDER_EMAIL or "").strip()
        if not sender:
            logger.error(
                "fn_email_sender skip send (no sender) request_id=%s sqs_message_id=%s to=%s event_type=%s",
                request_id,
                sqs_msg_id,
                email,
                event_type,
            )
            continue

        try:
            out = ses.send_email(
                Source=sender,
                Destination={"ToAddresses": [email]},
                Message={
                    "Subject": {"Data": subject},
                    "Body": {
                        "Text": {"Data": plain},
                        "Html": {"Data": html_body},
                    },
                },
            )
            mid = (out or {}).get("MessageId")
            logger.info(
                "fn_email_sender SES send_email ok request_id=%s sqs_message_id=%s event_type=%s to=%s from=%s MessageId=%s subject=%s",
                request_id,
                sqs_msg_id,
                event_type,
                email,
                sender,
                mid,
                subject[:120],
            )
        except ClientError as e:
            err = e.response.get("Error", {}) if e.response else {}
            logger.warning(
                "fn_email_sender SES send_email failed request_id=%s sqs_message_id=%s event_type=%s to=%s from=%s code=%s message=%s",
                request_id,
                sqs_msg_id,
                event_type,
                email,
                sender,
                err.get("Code"),
                err.get("Message"),
            )
        except Exception as e:
            logger.exception(
                "fn_email_sender SES send_email unexpected request_id=%s sqs_message_id=%s to=%s event_type=%s: %s",
                request_id,
                sqs_msg_id,
                email,
                event_type,
                e,
            )

    logger.info("fn_email_sender done request_id=%s", request_id)
