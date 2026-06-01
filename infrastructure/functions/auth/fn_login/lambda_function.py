import json
import boto3
import os
import uuid
import random
import datetime

dynamodb = boto3.resource("dynamodb")
cognito  = boto3.client("cognito-idp", region_name=os.environ.get("AWS_REGION", "us-east-1"))

users_table  = dynamodb.Table("WCDS_Users")
sq_table     = dynamodb.Table("WCDS_SecurityQuestions")
cipher_table = dynamodb.Table("WCDS_CaesarCipher")

CLIENT_ID = os.environ.get("COGNITO_CLIENT_ID", "")

PHRASES = [
    "CLOUD IS THE FUTURE",
    "WINTER IS COMING",
    "DISPATCH COMPLETE",
    "SECURE THE SYSTEM",
    "ACCESS GRANTED NOW",
    "MOUNTAINS ARE HIGH",
    "THE SKY IS CLEAR",
    "SERVICE IS RUNNING",
]


def lambda_handler(event, context):
    try:
        body = json.loads(event.get("body", "{}") or "{}")
    except Exception:
        body = {}

    user_id  = (body.get("user_id") or "").strip()
    password = body.get("password", "")

    if not user_id or not password:
        return _resp(400, {"error": "user_id and password are required"})

    # Support login by email or user_id
    user = None
    if "@" in user_id:
        # Treat as email - look up by email index
        result = users_table.query(
            IndexName="email-index",
            KeyConditionExpression="email = :email",
            ExpressionAttributeValues={":email": user_id}
        )
        items = result.get("Items", [])
        if items:
            user = items[0]
            user_id = user["userId"]  # Use actual userId for subsequent lookups
    else:
        # Look up by userId
        user = users_table.get_item(Key={"userId": user_id}).get("Item")
    
    if not user:
        return _resp(401, {"error": "Invalid credentials"})

    # Validate password via Cognito
    try:
        cognito.initiate_auth(
            AuthFlow="USER_PASSWORD_AUTH",
            AuthParameters={"USERNAME": user["email"], "PASSWORD": password},
            ClientId=CLIENT_ID,
        )
    except cognito.exceptions.NotAuthorizedException:
        return _resp(401, {"error": "Invalid credentials"})
    except cognito.exceptions.UserNotFoundException:
        return _resp(401, {"error": "Invalid credentials"})
    except Exception as e:
        return _resp(500, {"error": str(e)})

    # Fetch security question
    sq_item = sq_table.get_item(Key={"userId": user_id}).get("Item")
    if not sq_item:
        return _resp(500, {"error": "Account configuration error: security question missing"})

    # Generate Caesar cipher challenge using the user's stored shift key
    shift  = int(user.get("caesarShift", 3))
    phrase = random.choice(PHRASES)
    encrypted = _caesar_encrypt(phrase, shift)

    # Store the challenge session (expires in 10 minutes)
    session_id = str(uuid.uuid4())
    expiry     = int((datetime.datetime.utcnow() + datetime.timedelta(minutes=10)).timestamp())
    cipher_table.put_item(Item={
        "userId":          user_id,
        "sessionId":       session_id,
        "originalPhrase":  phrase,
        "encryptedPhrase": encrypted,
        "shiftKey":        shift,
        "expiryTimestamp": expiry,
        "isUsed":          False,
    })

    return _resp(200, {
        "status":            "challenge_required",
        "security_question": sq_item["question"],
        "caesar_challenge": {
            "session_id":       session_id,
            "encrypted_phrase": encrypted,
        },
    })


def _caesar_encrypt(text, shift):
    result = []
    for c in text:
        if c.isalpha():
            base = ord("A") if c.isupper() else ord("a")
            result.append(chr((ord(c) - base + shift) % 26 + base))
        else:
            result.append(c)
    return "".join(result)


def _resp(status, body):
    return {
        "statusCode": status,
        "headers": {"Content-Type": "application/json", "Access-Control-Allow-Origin": "*"},
        "body": json.dumps(body),
    }
