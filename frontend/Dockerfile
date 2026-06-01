# Frontend-only image (Vite build + nginx). API is expected at VITE_API_BASE_URL (e.g. API Gateway).
# Build from frontend directory:
#   docker compose -f docker-compose.yml build
#   docker build --build-arg VITE_API_BASE_URL=https://your-gateway... -t wcds-frontend .

FROM node:20-alpine AS build

WORKDIR /app

COPY package*.json ./
RUN npm ci

COPY . ./

ARG VITE_API_BASE_URL=
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}

RUN npm run build

FROM nginx:alpine

COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
