# WinterCloud Dispatch System (WCDS)

WCDS is a multi-cloud, serverless dispatch platform for winter service operations.
It combines AWS and GCP services to provide authentication, booking management, issue messaging, notifications, analytics, and a web application for clients and operators.

## Project Overview

WCDS supports the operational lifecycle for winter services:

- User registration, login, and session management
- Service and booking management
- Virtual assistant interactions (Dialogflow CX)
- Issue ticket creation and messaging (GCP Pub/Sub)
- Multi-channel notification fan-out (SNS/SQS/SES)
- Feedback collection and sentiment analytics (AWS Comprehend)
- Operator-facing analytics dashboard

The system is split across two cloud providers:

- **AWS** — authentication (Cognito/Lambda), notifications (Lambda/SNS/SQS/SES), and analytics (Lambda/Comprehend/DynamoDB)
- **GCP** — API gateway routing, serverless Java backend (Cloud Functions 2nd gen), Firestore, Pub/Sub, and Dialogflow CX chatbot runtime
- **React SPA** — consumes a single `/api` surface through the GCP gateway

## Architecture

```mermaid
flowchart LR
    U[User Browser] --> FE[React SPA]
    FE --> GW[GCP API Gateway /api/*]
    GW --> BE[GCP Cloud Functions 2nd gen - Java]

    BE --> FS[(Firestore)]
    BE --> AUTH[AWS Auth API - Cognito/Lambda]
    BE --> NOTIF[AWS Notifications API - Lambda/SNS/SQS/SES]
    BE --> AN[AWS Analytics API - Lambda/Comprehend/DynamoDB]
    BE --> DF[Dialogflow CX]
    BE --> PS[Pub/Sub Issue Pipelines]
```

## Module Status

| Module | Description | Status |
|--------|-------------|--------|
| 1 | User Management & Authentication (AWS Cognito/Lambda) | Complete |
| 2 | Virtual Assistant (Dialogflow CX + webhook) | Complete |
| 3 | Message Passing / Issue Tickets (Pub/Sub + GCP functions) | Complete |
| 4 | Notifications (SNS/SQS/SES + DynamoDB) | Complete |
| 5 | Analytics (Comprehend + DynamoDB + API Gateway, proxied via GCP backend) | Complete |
| 6 | Web Application (React + MUI + Cloud Run) | Complete |

## Repository Structure

```text
wcds/
  backend/                     # Java 17/21 (Gradle) serverless handlers for GCP Cloud Functions
  frontend/                    # React 18 + TypeScript + Vite SPA
  infrastructure/              # Terraform root + cloud modules + packaged function artifacts
    functions/
      analytics/               # AWS Lambda — feedback, statistics, login-stats
      auth/                    # AWS Lambda — register, login, security-check
      issues/                  # GCP Cloud Functions — issue tickets & messaging (Pub/Sub)
      notifications/           # AWS Lambda — notification save, trigger, email, read
    modules/
      aws/                     # Terraform modules: auth, notifications, analytics
      gcp/                     # Terraform modules: API gateway, Cloud Functions, Firestore, Cloud Run, Pub/Sub, Dialogflow
  docs/                        # Architecture diagrams, API collections, module design & test docs
    module3/                   # Issue Tickets — design, test plan, screenshots
    module4/                   # Notifications — design, test plan, env example
    module5/                   # Analytics — design
  deploy.sh                    # End-to-end deployment helper
```

## Technology Stack

### Frontend
- React 18 + TypeScript + Vite
- React Router v6
- Material UI (MUI)
- Axios with cookie/session-id support
- Docker + Nginx for production container

### Backend
- Java 17/21 (Gradle) — GCP Cloud Functions 2nd gen entry points
- Firestore — sessions, services, bookings, tickets
- Dialogflow CX webhook + chatbot proxy
- HTTP proxying to AWS module APIs with shared service API key

### Infrastructure / IaC
- Terraform — multi-provider root module
- GCP modules: API Gateway, Cloud Functions, Firestore, Pub/Sub, Cloud Run, Artifact Registry
- AWS modules: Cognito, Lambda, API Gateway, DynamoDB, SNS, SQS, SES, Comprehend

## Cloud Services

| Provider | Services |
|----------|----------|
| **GCP** | API Gateway, Cloud Functions (2nd gen), Firestore, Dialogflow CX, Pub/Sub, Cloud Run, Artifact Registry, Cloud Storage |
| **AWS** | Cognito, Lambda, API Gateway (HTTP), DynamoDB, SNS, SQS, SES, Comprehend |

## Getting Started

### Prerequisites

- Java 17+, Node.js 18+, Terraform ≥ 1.5, Docker, `gcloud` CLI
- AWS CLI profile configured for the Terraform AWS provider
- GCP credentials JSON path set in `infrastructure/terraform.tfvars`

### Configuration

Copy the example vars file and fill in your values:

```bash
cp infrastructure/terraform.tfvars.example infrastructure/terraform.tfvars
```

Key variables:

| Variable | Description |
|----------|-------------|
| `gcp_project_id` | GCP project ID |
| `gcp_region` | GCP region (e.g. `us-central1`) |
| `gcp_credentials_path` | Path to GCP service account JSON |
| `aws_region` | AWS region (e.g. `us-east-1`) |
| `aws_profile` | AWS CLI profile name |
| `firestore_database_id` | Firestore database ID |
| `environment` | Deployment environment tag |
| `wcds_api_key` | Shared internal API key (server-to-server only) |
| `ses_sender_email` | SES-verified sender address |

## Deployment

### Full deployment (recommended)

```bash
./deploy.sh
```

The script validates prerequisites, builds backend and frontend, pushes the frontend container image, and applies Terraform.

### Manual deployment

```bash
# Infrastructure
cd infrastructure
terraform init -reconfigure
terraform validate
terraform plan
terraform apply

# Backend JAR
cd ../backend
./gradlew shadowJar

# Frontend container
cd ../frontend
npm install && npm run build
docker build -t wcds-frontend .
```

## Development

### Frontend (local dev server)

```bash
cd frontend
cp .env.example .env          # fill in VITE_API_BASE_URL
npm install
npm run dev
```

### Backend (build)

```bash
cd backend
./gradlew clean build
```

### Infrastructure (validate only)

```bash
cd infrastructure
terraform validate
```

## Documentation

- Architecture diagrams: `docs/`
- API collection (Postman): `docs/WCDS-API-Gateway.postman_collection.json`
- Module 3 — Issue Tickets design & test plan: `docs/module3/`
- Module 4 — Notifications design & test plan: `docs/module4/`
- Module 5 — Analytics design: `docs/module5/design.md`
- Backend notes: `backend/README.md`
- Frontend notes: `frontend/README.md`

## Security Notes

- The frontend calls **only** the GCP `/api` gateway — it never calls AWS module APIs directly.
- The shared `x-api-key` is server-to-server only and must never be exposed to browser clients.
- All secrets (API keys, service account JSON, Terraform vars) are excluded from this repository via `.gitignore`.
- For Terraform state drift, use `terraform import` or `terraform state rm` before applying.

## License

Copyright © 2024 WinterSoft Technologies
