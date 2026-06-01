

CSCI 5410: Serverless Data Processing
SDP#2 - Winter Cloud Dispatch System - Sprint 2 Report
Vishwa Pravin
B01051807
Mahek Shah
B01043202
Sanif Ali Momin
B00979961


Date:                  	March 6th, 2026
Gitlab Repository: https://git.cs.dal.ca/pravin/wcds
Introduction
We have completed the following modules for sprint2. Module1(User Management & Authentication Module), Module 2 (Virtual Assistant Module (Chatbot)) and Module3 (Message passing module).

Architecture Diagram for WCDS:

We are using multi cloud for our application and some of the services are going to be of AWS and some of are of GCP. This is the overview of our application that we are going to build.
Module 1 - User Management & Authentication
Module 1 implements the User Management and Authentication system for the WinterCloud Dispatch System (WCDS). It provides a sequential 3-factor authentication mechanism that controls access to the platform for three user types: Registered Clients, Dispatch Operators, and Guests.
Objectives
Implement secure user registration with email verification via AWS Cognito
Enforce sequential multi-factor authentication (Factor 1 → Factor 2 → Factor 3)
Store user data, security questions, cipher challenges, and auth logs in DynamoDB
Expose Factor 2 and Factor 3 logic via AWS Lambda behind API Gateway
Provide a responsive React frontend for registration, login, and dashboard

System Architecture
Architecture Diagram Description
The authentication system follows a serverless architecture. The React frontend communicates with AWS Cognito directly for Factor 1, and calls AWS Lambda functions via API Gateway for Factors 2 and 3. All persistent data is stored in DynamoDB.

Authentication Flow:
User submits email and password → React calls AWS Cognito USER_PASSWORD_AUTH flow
Cognito validates credentials and returns JWT tokens (idToken, accessToken, refreshToken)
React extracts userId from idToken and calls API Gateway /security-question endpoint
Lambda retrieves the user's security question from WCDS_SecurityQuestions table
User submits answer → Lambda hashes it with stored salt and compares to stored hash
On success, React calls API Gateway /caesar-cipher endpoint to generate a challenge
Lambda generates a random phrase, encrypts it with a random Caesar shift, stores session in WCDS_CaesarCipher with 5-minute TTL
User decodes the phrase and submits → Lambda validates and logs result in WCDS_AuthLog
On success, React displays the role-aware Dashboard
AWS Services Used
Service
Role
Factor
AWS Cognito User Pool
Username/password authentication, email verification, JWT token issuance
Factor 1
AWS DynamoDB
Stores users, security Q&A, cipher sessions, auth logs
All
AWS Lambda
Security question validation and Caesar cipher generation/validation
Factor 2 & 3
AWS API Gateway
HTTP API proxy between React frontend and Lambda functions
Factor 2 & 3

Database Design (DynamoDB)
Four DynamoDB tables are used, all provisioned with on-demand (PAY_PER_REQUEST) billing to avoid cost overruns in the Academy environment.
WCDS_Users
Stores core profile data for every registered user.
Attribute
Type
Description
userId (PK)
String
Cognito sub (UUID) — unique per user
email
String
User email — also indexed via email-index GSI
userType
String
GUEST, CLIENT, or OPERATOR
firstName
String
User first name
lastName
String
User last name
registrationDate
String
ISO 8601 timestamp of sign-up
lastLoginDate
String
ISO 8601 timestamp of last login
isActive
Boolean
Account active status


WCDS_SecurityQuestions
Stores each user's Factor 2 security question and a salted SHA-256 hash of their answer. The plain-text answer is never stored.
Attribute
Type
Description
userId (PK)
String
Matches userId in WCDS_Users
question
String
Security question text chosen at registration
answerHash
String
SHA-256 hash of answer + salt
salt
String
16-byte random hex salt, unique per user
createdDate
String
ISO 8601 timestamp
lastUpdatedDate
String
ISO 8601 timestamp of last change


WCDS_CaesarCipher
Stores temporary Factor 3 challenge sessions. TTL is enabled on expiryTimestamp so DynamoDB auto-deletes expired challenges.
Attribute
Type
Description
userId (PK)
String
User attempting authentication
sessionId (SK)
String
UUID generated per login attempt
originalPhrase
String
Plain-text phrase the user must decode
encryptedPhrase
String
Caesar-encrypted phrase shown to user
shiftKey
Number
Random shift value (1-25)
expiryTimestamp
Number
Unix timestamp — TTL attribute, auto-deletes after 5 min
isUsed
Boolean
Prevents replay attacks — set to true after first validation
attempts
Number
Tracks failed attempt count


WCDS_AuthLog
Audit trail for all authentication events across all three factors.
Attribute
Type
Description
userId (PK)
String
The user who attempted authentication
timestamp (SK)
String
ISO 8601 timestamp — sort key for ordering
authFactor
String
COGNITO, SECURITY_Q, or CAESAR
status
String
SUCCESS or FAILURE
failureReason
String
Populated on FAILURE — reason for rejection

Pseudo-code
User Registration
FUNCTION registerUser(email, password, firstName, lastName, userType):
  VALIDATE all fields are non-empty
  VALIDATE password length >= 8, contains upper, lower, number, symbol
  CALL Cognito.signUp(email, password, attributes)
  STORE userId = response.UserSub
  PROMPT user to choose security question and provide answer
  HASH answer using SHA-256 with random salt
  CALL Lambda set_question(userId, question, hashedAnswer, salt)
  PROMPT user to enter email verification code
  CALL Cognito.confirmSignUp(email, code)
  REDIRECT to Login page
END FUNCTION


Factor 1 — Cognito Login
FUNCTION factor1Login(email, password):
  CALL Cognito.initiateAuth(USER_PASSWORD_AUTH, email, password)
  IF success:
    EXTRACT userId, userType from idToken JWT payload
    CHECK localStorage for pending security question from registration
    IF pending question exists for this userId:
      CALL Lambda set_question(userId, question, answer)
      CLEAR localStorage
    CALL Lambda get_question(userId)  // fetch Factor 2 question
    ADVANCE to Factor 2
  ELSE:
    DISPLAY error message
END FUNCTION


Factor 2 — Security Question
FUNCTION factor2Validate(userId, userAnswer):
  CALL API Gateway POST /security-question
    BODY: { action: validate_answer, userId, answer }
  Lambda HANDLER:
    FETCH item from WCDS_SecurityQuestions WHERE userId = userId
    COMPUTE hash = SHA256(userAnswer.toLowerCase() + item.salt)
    IF hash == item.answerHash:
      LOG SUCCESS to WCDS_AuthLog
      RETURN { verified: true }
    ELSE:
      LOG FAILURE to WCDS_AuthLog
      RETURN { verified: false }
  IF verified: ADVANCE to Factor 3
  ELSE: DISPLAY incorrect answer error
END FUNCTION


Factor 3 — Caesar Cipher
FUNCTION factor3Generate(userId):
  CALL API Gateway POST /caesar-cipher
    BODY: { action: generate, userId }
  Lambda HANDLER:
    SELECT random phrase from PHRASES list
    GENERATE random shift (1-25)
    ENCRYPT phrase using Caesar cipher with shift
    CREATE sessionId = UUID()
    SET expiryTimestamp = now + 5 minutes
    STORE session in WCDS_CaesarCipher
    RETURN { sessionId, encryptedPhrase, hint: 'Shift: N' }
  DISPLAY encrypted phrase and shift hint to user
END FUNCTION

FUNCTION factor3Validate(userId, sessionId, userAnswer):
  CALL API Gateway POST /caesar-cipher
    BODY: { action: validate, userId, sessionId, answer }
  Lambda HANDLER:
    FETCH session from WCDS_CaesarCipher
    IF session.isUsed OR now > session.expiryTimestamp: RETURN error
    IF userAnswer.toUpperCase() == session.originalPhrase:
      MARK session as used
      LOG SUCCESS to WCDS_AuthLog
      RETURN { verified: true }
    ELSE:
      LOG FAILURE to WCDS_AuthLog
      RETURN { verified: false }
  IF verified: LOAD Dashboard
END FUNCTION


Activity Diagram/Flowchart
The following describes the complete authentication activity flow. Here’s the diagram link on gitlab: 
docs/WCDS_Module1_Flowcharts.drawio.png · Development · Vishwa Pravin / WCDS · GitLab



Module 2 - Virtual Assistant Module (Chatbot)
Objectives
This is the chatbot module for the winter cloud dispatch system. It provides an intelligent conversational agent for all types of users in the system (Guest, Registered Clients). 
System Architecture:
GCP Services:
The services that we are using to build it are.
GCP Dialogflow
GCP Firestore
GCP Cloud Function
The complete flow of its working is shown in the flow chart attached below. The frontend for this module is also completed and in working condition. 
Pseudo-code:
ALGORITHM handleWebhookRequest
INPUT: httpRequest (HTTP request from Dialogflow), httpResponse (HTTP response object)
OUTPUT: void (writes response to httpResponse)


BEGIN
  httpResponse.setContentType("application/json")
   TRY
    dialogflowRequest ← parseJSON(httpRequest.getInputStream())
   
    intentName ← dialogflowRequest.intentInfo.displayName
    tag ← dialogflowRequest.fulfillmentInfo.tag
   
    dialogflowResponse ← routeToHandler(intentName, tag, dialogflowRequest)
   
    writer ← httpResponse.getWriter()
    writer.write(toJSON(dialogflowResponse))
   
  CATCH exception
    httpResponse.setStatusCode(500)
   
    errorResponse ← DialogflowResponse.error(
      "Sorry, I encountered an error. Please try again."
    )
   
    writer ← httpResponse.getWriter()
    writer.write(toJSON(errorResponse))
  END TRY
END


FUNCTION routeToHandler(intentName, tag, request)
  INPUT: intentName (String), tag (String), request (DialogflowRequest)
  OUTPUT: response (DialogflowResponse)
 
  BEGIN
    handlers ← {
      "NavigationHelp": new NavigationHelpHandler(),
      "ServiceLookup": new ServiceLookupHandler(),
      "BookingLookup": new BookingLookupHandler(),
      "SubmitConcern": new SubmitConcernHandler()
    }
   
    handler ← handlers.get(intentName)
   
    IF handler IS NULL AND tag IS NOT NULL AND tag IS NOT EMPTY THEN
      normalizedTag ← convertToPascalCase(tag)
      handler ← handlers.get(normalizedTag)
    END IF
   
    IF handler IS NULL THEN
      logWarn("No handler found for intent: " + intentName + ", tag: " + tag)
      RETURN DialogflowResponse.text(
        "I can help you with navigation, service lookup, booking lookup, and submitting concerns."
      )
    END IF
   
    RETURN handler.handle(request)
  END
END



Preconditions:
`httpRequest` contains valid JSON from Dialogflow
Cloud Function has permissions to access Firestore, DynamoDB, Pub/Sub
Handler classes are properly initialized

Postconditions:
Returns valid DialogflowResponse JSON
All errors are caught and handled gracefully
Response written to httpResponse
Conversation saved to Firestore (if applicable)
Activity Diagram/Flowchart:
Module3 - Message Passing Module
Overview
This module handles creation of issue tickets and sending messages between the client and the operator. The client opens an issue ticket with the operator for the booking and sends messages on it. Similarly the operator can reply to the messages sent on the ticket.

Note that the module3 in the document states that the concern should be forwarded to a random operator but in our case the client chooses the dispatch operator for the service when they book the service hence the issue (concern) will get sent to that chosen dispatch operator.

For this module gcp cloud run functions + firestore is used. GCP Pub/sub is actually  not needed since the client could directly call the create_issue_ticket (described below) and send_message (described below) using the gcp cloud run http endpoints, but to demonstrate usage of pubsub we used it to split the create_issue_ticket into two parts
create_issue_ticket - GCP cloud run function which publishes to wcds-concerns topic
create_issue_ticket_receiver - Subscriber to the topic which creates the ticket on firestore

Then the operator and client use send_message to send messages between them.

Also have added two more cloud run functions (get_issue_ticket & get_issue_tickets) for the backend to be able to get information on tickets. All the code for module3 is in the gitlab repo. deploy.sh fully deploys all the functions + pubsub topic on GCP.
System Architecture
Architecture Diagram (module3/architecture.png)


There are five Cloud Functions split into two groups: the Pub/Sub publisher/subscriber pair for ticket creation, and three HTTP functions for messaging and reads.

create_issue_ticket (POST)

Takes a booking_reference_code and a title. Pre-generates a UUID for the ticket ID, then publishes the concern to the wcds-concerns Pub/Sub topic. Returns {"issue_ticket_id": "...", "status": "pending"} right away — the actual ticket creation happens asynchronously in the subscriber.

create_issue_ticket_receiver (Pub/Sub subscriber)

Triggered by messages on the wcds-concerns topic. Receives the concern, calls the Module 1.5 booking API to look up the client, operator, and worker for that booking, then writes the ticket to Firestore using the pre-generated ID. Notifies the operator and worker via Module 4 once the ticket is saved.

send_message (POST)

Takes a sender_id, issue_ticket_id, and message_text. Checks that the sender is a participant on the ticket before writing. Saves the message under the ticket as a subcollection entry, updates last_updated_at, and notifies everyone else on the ticket. Returns {"status": "sent"}.

get_issue_ticket (GET)

Takes a ticket id as a query param. Returns the full ticket document plus all its messages. Any caller with a valid API key can fetch any ticket.

get_issue_tickets (GET)

Takes a user_id as a query param. Returns a list of all tickets that user is a participant in, sorted by most recently updated. Returns summary fields only — no message history.
Pub/Sub Flow
POST /create_issue_ticket  →  publishes to wcds-concerns topic
                                         ↓
                 create_issue_ticket_receiver (Pub/Sub subscriber)
                                         ↓
                          Firestore write + Module 4 notify (mocked
                                                             here)


The topic wcds-concerns is created once in GCP. When create_issue_ticket_receiver is deployed with --trigger-topic, GCP automatically creates the push subscription connecting it to the topic.
Firestore Data Structure
Tickets live in the issue_tickets collection. Each ticket stores a participant_ids array used for Firestore array_contains queries. Messages are stored in a subcollection under each ticket (issue_tickets/{id}/messages).

Field
Type
Notes
issue_ticket_id
string
UUID
title
string
Short description
booking_reference_code
string
Links back to the booking
client_id
string


operator_id
string


worker_id
string
Optional
participant_ids
array
All three IDs — used for queries
status
string
"open" or "resolved"
created_at
timestamp


last_updated_at
timestamp
Updated on every message


A composite Firestore index on participant_ids (Array Contains) + last_updated_at (Descending) is needed for the get_issue_tickets query. All HTTP endpoints require an x-api-key header. Five env vars are used: WCDS_API_KEY, GCP_PROJECT_ID, PUBSUB_TOPIC, BOOKING_API_URL, and NOTIFICATION_TRIGGER_URL.
Testplan and Execution
Setup
create_issue_ticket_receiver calls two external services at runtime: the Module 1.5 booking API and the Module 4 notification trigger. Since neither was live during testing, a local Flask mock server (test_module3/server.py) was used to simulate both.

The mock server handles:

GET /internal/bookings/<code> — returns a fake booking with test-client-001, test-operator-001, test-worker-001
POST /notifications/trigger — logs the payload and returns success

ngrok was used to expose the local server publicly so the deployed GCP functions could reach it. The ngrok URL was set as BOOKING_API_URL and NOTIFICATION_TRIGGER_URL in module3/.env.yaml. The Pub/Sub topic wcds-concerns was created once in GCP before deploying, and the five functions were deployed using deploy.sh.
Test Execution
All five functions were tested against the live deployed endpoints at https://europe-west1-wcds-488704.cloudfunctions.net.

Create issue ticket

curl -X POST https://europe-west1-wcds-488704.cloudfunctions.net/create_issue_ticket \
  -H "x-api-key: <key>" \
  -H "Content-Type: application/json" \
  -d '{"booking_reference_code": "BK-2026-001", "title": "Worker has not arrived"}'


Response:

{"issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e", "status": "pending"}


The HTTP function published the concern to Pub/Sub and returned immediately. The create_issue_ticket_receiver subscriber then processed the message — calling the mock booking API to resolve the three participant IDs, writing the ticket to Firestore, and triggering the notification. The mock server printed the NEW_MESSAGE_CONCERN payload confirming the end-to-end Pub/Sub flow worked.

Send a message

curl -X POST https://europe-west1-wcds-488704.cloudfunctions.net/send_message \
  -H "x-api-key: <key>" \
  -H "Content-Type: application/json" \
  -d '{"sender_id": "test-client-001", "issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e", "message_text": "Hello, where is the worker?"}'


Response:

{"status": "sent"}


Message was saved to the Firestore subcollection and last_updated_at was updated on the ticket. The mock server printed the NEW_MESSAGE_REPLY notification payload.

Get a single ticket

curl "https://europe-west1-wcds-488704.cloudfunctions.net/get_issue_ticket?id=816e03e2-868a-45c5-ad47-e0ffe1144f9e" \
  -H "x-api-key: <key>"


Response:

{
    "title": "Worker has not arrived",
    "client_id": "test-client-001",
    "last_updated_at": "2026-02-28T19:25:34.444887+00:00",
    "status": "open",
    "booking_reference_code": "BK-2026-001",
    "operator_id": "test-operator-001",
    "created_at": "2026-02-28T19:21:26.568633+00:00",
    "participant_ids": ["test-client-001", "test-operator-001", "test-worker-001"],
    "worker_id": "test-worker-001",
    "issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e",
    "messages": [
        {
            "message_id": "3U0pPGQUttOHI1mygmwX",
            "sender_id": "test-client-001",
            "message_text": "Hello, where is the worker?",
            "sent_at": "2026-02-28T19:25:34.444887+00:00"
        }
    ]
}

The full ticket returned with all fields and the message from the previous step. The created_at timestamp confirms the ticket was written by the Pub/Sub subscriber after it processed the concern, not at the time of the HTTP call.

Get all tickets for a user

curl "https://europe-west1-wcds-488704.cloudfunctions.net/get_issue_tickets?user_id=test-client-001" \
  -H "x-api-key: <key>"


Response:

{
    "issue_tickets": [
        {
            "issue_ticket_id": "816e03e2-868a-45c5-ad47-e0ffe1144f9e",
            "title": "Worker has not arrived",
            "booking_reference_code": "BK-2026-001",
            "status": "open"
        },
        {
            "issue_ticket_id": "6a75b013-df52-410d-b09f-0ba081afbbca",
            "title": "Worker has not arrived",
            "booking_reference_code": "BK-2026-001",
            "status": "open"
        }
    ]
}


The array_contains + order_by Firestore query returned both tickets for the test user, sorted by most recently updated. The composite Firestore index was confirmed to be working.

All five functions passed. The Pub/Sub flow — publishing the concern, subscriber receiving it, booking lookup, Firestore write, and notification trigger — worked end-to-end as expected.

Screenshots
GCP Cloud Run Functions (module3/screenshots/cloudrun.png)


Firestore Documents(module3/screenshots/firestore.png)

Pubsub topic (module3/screenshots/pubsub.png)

References
[1] "Cloud Functions overview," Google Cloud Documentation. [Online]. Available: https://cloud.google.com/functions/docs/concepts/overview. [Accessed: 27-Feb-2026].

[2] "Write HTTP functions," Google Cloud Documentation. [Online]. Available: https://cloud.google.com/functions/docs/writing/write-http-functions. [Accessed: 21-Feb-2026].

[3] "Use Pub/Sub to trigger a function," Google Cloud Documentation. [Online]. Available: https://cloud.google.com/functions/docs/calling/pubsub. [Accessed: 21-Feb-2026].

[4] "Publish messages to topics," Google Cloud Pub/Sub Documentation. [Online]. Available: https://cloud.google.com/pubsub/docs/publish-receive-messages-client-library. [Accessed: 23-Feb-2026].

[5] "Add data to Cloud Firestore," Google Cloud Firestore Documentation. [Online]. Available: https://cloud.google.com/firestore/docs/manage-data/add-data. [Accessed: 25-Feb-2026].

[6] "Get data with Cloud Firestore," Google Cloud Firestore Documentation. [Online]. Available: https://cloud.google.com/firestore/docs/query-data/get-data. [Accessed: 25-Feb-2026].

[7] "Query Firestore databases," Google Cloud Firestore Documentation. [Online]. Available: https://cloud.google.com/firestore/docs/query-data/queries. [Accessed: 26-Feb-2026].

[8] "Manage composite indexes in Cloud Firestore," Google Cloud Firestore Documentation. [Online]. Available: https://cloud.google.com/firestore/docs/query-data/indexing. [Accessed: 26-Feb-2026].

[9] "Deploy a Cloud Function," Google Cloud Documentation. [Online]. Available: https://cloud.google.com/functions/docs/deploy. [Accessed: 27-Feb-2026].

[10] "Create and manage topics," Google Cloud Pub/Sub Documentation. [Online]. Available: https://cloud.google.com/pubsub/docs/create-topic. [Accessed: 21-Feb-2026].

