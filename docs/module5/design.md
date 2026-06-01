# Module 5 — Analytics & Feedback (Design)

**System:** WinterCloud Dispatch System (WCDS)  
**Date:** April 2026

Module 5 provides **feedback capture with sentiment analysis**, **aggregated statistics**, and **login telemetry** for operators and dashboards. The authoritative analytics store for this implementation lives on **AWS** (DynamoDB + Comprehend + Lambda + API Gateway). The **GCP API Gateway** backend proxies the SPA so the browser never holds the shared `x-api-key` for Module 5.

---

## Scope & completion status

| Area | Status | Notes |
|------|--------|--------|
| Feedback submit + Comprehend sentiment | Complete | `POST /feedback` Lambda |
| Feedback list + optional filter | Complete | `GET /feedback` Lambda, GSI on `serviceType` |
| Cross-service statistics | Complete | `GET /statistics` Lambda |
| Login counter (post–security check) | Complete | `POST /statistics/login` Lambda; triggered from GCP `AuthSecurityCheckFunction` |
| Operator FE (admin analytics, sentiment UI) | Complete | React; uses `/api/stats` + `/api/feedback` |
| FEEDBACK_RECEIVED notifications | Complete | Optional call from submit Lambda to Module 4 trigger URL |
| BigQuery / Looker Studio / QuickSight | Partial / optional | Not required for core flow; can be wired for BI later |
| Legacy `module.gcp_analytics` BigQuery tables | Removed from typical apply | May exist in older state; not part of current Module 5 path |

---

## What it does (one paragraph)

Clients submit feedback through the **same** `/api/feedback` route as before; the **GCP Cloud Function** validates the session, enriches payload from Firestore booking (service type, operator/worker IDs), and **POSTs** to the AWS analytics API with `x-api-key`. AWS stores rows in DynamoDB, runs **Amazon Comprehend** `DetectSentiment` on the comment, and may fan out **FEEDBACK_RECEIVED** to Module 4. Operators open **Admin Analytics** in the SPA; the UI loads `/api/stats`, which merges **Firestore booking/issue counts** with **Module 5 `/statistics`** for sentiment breakdown and login stats.

---

## High-level architecture

```mermaid
flowchart TB
    subgraph Browser
        SPA["React SPA\n(VITE_API_BASE_URL → GCP API Gateway)"]
    end

    subgraph GCP["GCP"]
        GW["API Gateway\n/api/*"]
        CF_F["Cloud Function\nFeedbackPost / FeedbackGet"]
        CF_S["Cloud Function\nStatsGet"]
        CF_A["Cloud Function\nAuthSecurityCheck"]
        FS[("Firestore\nbookings, sessions")]
    end

    subgraph AWS["AWS — Module 5"]
        APIG["HTTP API\nAnalytics"]
        L_SUB["Lambda submit_feedback"]
        L_GET["Lambda get_feedback"]
        L_STAT["Lambda get_statistics"]
        L_LOGIN["Lambda update_login_stats"]
        DDB_F[("DynamoDB\nwcds-{env}-feedback")]
        DDB_U[("DynamoDB\nwcds-{env}-user-stats")]
        CMP["Amazon Comprehend\nDetectSentiment"]
    end

    M4["Module 4\nPOST /notifications/trigger"]

    SPA -->|JWT/session cookie + x-session-id| GW
    GW --> CF_F
    GW --> CF_S
    GW --> CF_A

    CF_F --> FS
    CF_F -->|POST /feedback + x-api-key| APIG
    CF_S --> FS
    CF_S -->|GET /statistics + x-api-key| APIG
    CF_A --> FS
    CF_A -->|POST /statistics/login + x-api-key| APIG

    APIG --> L_SUB
    APIG --> L_GET
    APIG --> L_STAT
    APIG --> L_LOGIN

    L_SUB --> CMP
    L_SUB --> DDB_F
    L_SUB -.->|optional| M4
    L_GET --> DDB_F
    L_STAT --> DDB_F
    L_STAT --> DDB_U
    L_LOGIN --> DDB_U
```

---

## HTTP API (AWS — all require `x-api-key`)

| Method | Path | Purpose |
|--------|------|---------|
| POST | `/feedback` | Submit feedback; sentiment; store DynamoDB; optional notification |
| GET | `/feedback` | List feedback; optional `?serviceType=` |
| GET | `/statistics` | Aggregate feedback + user stats |
| POST | `/statistics/login` | Increment login count / last login for a user |

Base URL: Terraform output `analytics_api_endpoint` (API Gateway).

---

## DynamoDB (conceptual schema)

**Table `wcds-{environment}-feedback`** (PK `feedbackId`)

- Typical attributes: `userId`, `userEmail`, `bookingReferenceCode`, `serviceType`, `rating`, `comment`, `sentiment`, sentiment score fields, `submittedAt`, `operatorId`, `workerId`  
- GSI: `serviceType-index` for filtered listing  

**Table `wcds-{environment}-user-stats`** (PK `userId`)

- `loginCount`, `lastLoginDate`, `userType`, `email` (as updated by login Lambda)

---

## Integration with GCP backend (pseudo-code)

### Feedback POST (`FeedbackPostFunction`)

```
session ← validateSession(readSessionId(request))
body ← readJsonBody(request)
booking ← firestore.getBooking(body.booking_reference_code)
payload ← {
  userId: session.user_id,
  userEmail: session.email,
  bookingReferenceCode: body.booking_reference_code,
  serviceType: booking?.service_access_code ?? "UNKNOWN",
  rating: body.rating,
  comment: body.comment,
  operatorId: booking?.operator_id,
  workerId: first(booking?.worker_ids)
}
response ← HTTP_POST(ANALYTICS_API_URL + "/feedback", payload, headers: { "x-api-key": WCDS_API_KEY })
return proxyJson(response)
```

### Feedback GET (`FeedbackGetFunction`)

```
serviceCode ← queryParam("service_access_code")
url ← ANALYTICS_API_URL + "/feedback"
if serviceCode present then url += "?serviceType=" + encode(serviceCode)
response ← HTTP_GET(url, headers: { "x-api-key": WCDS_API_KEY })
return proxyJson(response)
```

### Stats GET (`StatsGetFunction`)

```
session ← validateSession(...)
bookings ← firestore.listBookings(role, userId, ...)
issues ← firestore.countIssueTickets(userId)
agg ← HTTP_GET(ANALYTICS_API_URL + "/statistics", x-api-key)
merge booking counts + issues with agg.feedback + agg.users
return JSON { total_bookings, ..., sentiment_breakdown?, analytics_users?, analytics_error? }
```

### After successful login (`AuthSecurityCheckFunction`)

```
if upstream security_check status == "ok" then
  createSessionInFirestore(...)
  fire-and-forget HTTP_POST(ANALYTICS_API_URL + "/statistics/login", {
    userId, userType: role, email
  }, x-api-key)
```

---

## Lambda behaviour (pseudo-code)

### `submit_feedback`

```
require x-api-key
parse JSON: userId, serviceType, rating, comment, ...
sentiment, scores ← comprehend.detectSentiment(comment)
item ← { feedbackId: uuid, ..., sentiment, scores, submittedAt: now }
dynamodb.put(item)
if NOTIFICATION_TRIGGER_URL set then
  POST trigger with event_type FEEDBACK_RECEIVED and recipients operator/worker
return 201 { feedbackId, sentiment, submittedAt }
```

### `get_feedback`

```
require x-api-key
if query serviceType then query GSI else scan (with limit)
sort by submittedAt desc
return { feedback, summary }
```

### `get_statistics`

```
require x-api-key
scan feedback table → count, avgRating, sentiment histogram
scan user_stats → totalLogins, activeUsersLast7Days
return { feedback: {...}, users: {...} }
```

### `update_login_stats`

```
require x-api-key
dynamodb.updateItem(userId, ADD loginCount 1, SET lastLoginDate, userType, email)
return { status: updated }
```

---

## Activity diagram — submit feedback (end-to-end)

```mermaid
flowchart TD
    A([Client: submit feedback]) --> B{Session valid?}
    B -->|no| C[401 / error]
    B -->|yes| D[Load booking from Firestore]
    D --> E[POST AWS /feedback with API key]
    E --> F{AWS OK?}
    F -->|no| G[Return proxy error]
    F -->|yes| H[Comprehend + DynamoDB write]
    H --> I{Notify Module 4?}
    I -->|configured| J[POST notifications/trigger]
    I -->|skip| K[Done]
    J --> K
    K --> L([201 + feedback id to SPA])
```

---

## Activity diagram — operator views analytics

```mermaid
flowchart TD
    O([Operator opens Admin Analytics]) --> P[GET /api/stats via Gateway]
    P --> Q[StatsGetFunction]
    Q --> R[Firestore: bookings + issues]
    Q --> S[GET AWS /statistics]
    S --> T{Merge OK?}
    T --> U[JSON: KPIs + sentiment_breakdown + analytics_users + analytics_error?]
    U --> V([MUI dashboard renders])
```

---

## Environment variables (GCP functions relevant to Module 5)

| Variable | Used by | Purpose |
|----------|---------|---------|
| `ANALYTICS_API_URL` | Feedback*, Stats* | Base URL of AWS analytics HTTP API (no trailing path) |
| `WCDS_API_KEY` | All proxied AWS calls | Must match analytics Lambdas’ `WCDS_API_KEY` |

AWS Lambdas: see `infrastructure/modules/aws/analytics/main.tf` (`FEEDBACK_TABLE_NAME`, `USER_STATS_TABLE_NAME`, `NOTIFICATION_TRIGGER_URL`, etc.).

---

## Terraform layout

- Module: `infrastructure/modules/aws/analytics/`  
- Root wiring: `module "aws_analytics"` in `infrastructure/main.tf`  
- Backend env: `analytics_api_url` passed into `module.gcp_serverless_backend`  

---

## References

- Module 4 design (notifications): `module4/design.md`  
- Cross-module flows & pseudo-code: `docs/MODULES_FLOW_AND_PSEUDOCODE.md`  
