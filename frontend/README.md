# WCDS Frontend

React + TypeScript frontend for the WinterCloud Dispatch System.

## Tech Stack

- React 18
- TypeScript
- Vite (build tool)
- React Router (navigation)
- Material UI (MUI)
- Axios (HTTP client)

## Setup

1. Install dependencies:
```bash
npm install
```

2. Configure environment variables:
```bash
cp .env.example .env
```

Edit `.env` with your actual API endpoints and configuration.

3. Start development server:
```bash
npm run dev
```

The app will be available at `http://localhost:5173`

## Build

Create production build:
```bash
npm run build
```

Preview production build:
```bash
npm run preview
```

## Project Structure (simplified)

```
frontend/
├── src/
│   ├── api/                      # Axios client and typed API wrappers
│   ├── components/
│   │   └── layout/               # App shell (navigation, frame)
│   ├── pages/                    # Route pages (landing, auth, app)
│   ├── App.tsx                   # Route configuration
│   ├── main.tsx                  # Entry point
│   └── theme.ts                  # MUI theme
├── index.html
├── vite.config.ts
└── package.json
```

## Features

### Current Implementation
- Navigation between landing, auth, dashboard, services, bookings, chatbot, tickets, feedback, and admin pages
- Attractive, responsive layout built with Material UI
- Typed API layer prepared for backend integration with all WCDS modules

### TODO - Backend Integration
- [ ] Connect to AWS/GCP backends for authentication and bookings
- [ ] Integrate Dialogflow CX webhook for chatbot
- [ ] Replace mock data with actual API calls
- [ ] Implement full booking and feedback flows

## Environment Variables

See `.env.example` for required configuration.

## Deployment

### Docker

`docker-compose.yml` in this folder uses **`context: .`** and **`dockerfile: Dockerfile`**. Cloud Run image builds from the same file via **`deploy.sh`** (`docker build -f frontend/Dockerfile frontend`). Run compose from `frontend/`:

```bash
cd frontend
# Optional: export VITE_API_BASE_URL or put it in a .env file beside docker-compose.yml
export VITE_API_BASE_URL=https://your-api-gateway.example.com
docker compose build
docker compose up
```

Build the image manually (same Dockerfile):

```bash
cd frontend
docker build --build-arg VITE_API_BASE_URL=https://your-api-gateway.example.com -t wcds-frontend .
docker run -p 80:80 wcds-frontend
```

