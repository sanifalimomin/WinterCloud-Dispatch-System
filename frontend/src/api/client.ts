import axios from "axios";

const BASE_URL =
  ((import.meta as { env?: { VITE_API_BASE_URL?: string } }).env?.VITE_API_BASE_URL ??
  "http://localhost:8080") + "/api";

export const apiClient = axios.create({
  baseURL: BASE_URL,
  headers: {
    "Content-Type": "application/json"
  },
  withCredentials: true 
});

const SESSION_ID_STORAGE_KEY = "wcds_session_id";

type UnauthorizedHandler = () => void;
let unauthorizedHandler: UnauthorizedHandler | null = null;

export function registerUnauthorizedHandler(handler: UnauthorizedHandler | null) {
  unauthorizedHandler = handler;
}

apiClient.interceptors.response.use(
  (res) => res,
  (error) => {
    const status = error.response?.status;
    const isAuthMeCheck = Boolean(error.config?.url?.endsWith("/auth/me"));
    if (status === 401 && !isAuthMeCheck) {
      unauthorizedHandler?.();
    }
    return Promise.reject(error);
  }
);

export function setAuthToken(token: string | null) {
  if (token) {
    apiClient.defaults.headers.common.Authorization = `Bearer ${token}`;
  } else {
    delete apiClient.defaults.headers.common.Authorization;
  }
}

export function setSessionId(sessionId: string | null) {
  if (sessionId && sessionId.trim()) {
    localStorage.setItem(SESSION_ID_STORAGE_KEY, sessionId.trim());
  } else {
    localStorage.removeItem(SESSION_ID_STORAGE_KEY);
  }
}

function getSessionId(): string | null {
  const value = localStorage.getItem(SESSION_ID_STORAGE_KEY);
  return value && value.trim() ? value.trim() : null;
}

apiClient.interceptors.request.use((config) => {
  const sessionId = getSessionId();
  if (sessionId) {
    config.headers = config.headers ?? {};
    (config.headers as Record<string, string>)["x-session-id"] = sessionId;
  }
  return config;
});

