import { apiClient } from "../api/client";

export type ChatbotMessageRequest = {
  message: string;
};

export type ChatbotMessageResponse = {
  status?: "ok" | "error";
  response?: string;
  error?: string;
  data?: Record<string, unknown>;
  intent?: string;
};

export async function sendChatbotMessage(text: string): Promise<ChatbotMessageResponse> {
  const res = await apiClient.post<unknown>("/chatbot/message", {
    message: text
  } satisfies ChatbotMessageRequest);
  return normalizeChatbotResponse(res.data);
}

function normalizeChatbotResponse(raw: unknown): ChatbotMessageResponse {
  if (typeof raw === "string") {
    const trimmed = raw.trim();
    if ((trimmed.startsWith("{") && trimmed.endsWith("}")) || (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
      try {
        const parsed = JSON.parse(trimmed) as unknown;
        return normalizeChatbotResponse(parsed);
      } catch {
        return { status: "ok", response: raw };
      }
    }
    return { status: "ok", response: raw };
  }
  if (raw && typeof raw === "object") {
    const normalized = normalizeDialogflowEnvelope(raw as Record<string, unknown>);
    if (normalized) return normalized;
    return raw as ChatbotMessageResponse;
  }
  return { status: "error", error: "Empty chatbot response" };
}

function normalizeDialogflowEnvelope(raw: Record<string, unknown>): ChatbotMessageResponse | null {
  const topLevel = readTopLevelResponse(raw);
  if (topLevel) return topLevel;

  const fulfillment = readObject(raw.fulfillmentResponse) ?? readObject(raw.fulfillment_response);
  const firstMessage = firstMessageObject(fulfillment?.messages);
  if (!firstMessage) return null;

  const payload = readObject(firstMessage.payload);
  const text = firstMessageText(firstMessage);

  if (payload) {
    return {
      status: payload.status === "error" ? "error" : "ok",
      response: readString(payload.response) ?? text ?? undefined,
      error: readString(payload.error) ?? undefined,
      data: readRecord(payload.data),
      intent: readString(payload.intent) ?? undefined
    };
  }

  if (!text) return null;
  return { status: "ok", response: text };
}

function readTopLevelResponse(raw: Record<string, unknown>): ChatbotMessageResponse | null {
  const hasKnownKey =
    "status" in raw ||
    "response" in raw ||
    "error" in raw ||
    "intent" in raw ||
    "data" in raw;
  if (!hasKnownKey) return null;

  const status = raw.status === "error" ? "error" : raw.status === "ok" ? "ok" : undefined;
  return {
    status,
    response: readString(raw.response) ?? undefined,
    error: readString(raw.error) ?? undefined,
    data: readRecord(raw.data),
    intent: readString(raw.intent) ?? undefined
  };
}

function firstMessageObject(messages: unknown): Record<string, unknown> | null {
  if (!Array.isArray(messages)) return null;
  for (const item of messages) {
    const obj = readObject(item);
    if (obj) return obj;
  }
  return null;
}

function firstMessageText(message: Record<string, unknown>): string | null {
  const textObj = readObject(message.text);
  if (!textObj) return null;
  const values = textObj.text;
  if (!Array.isArray(values)) return null;
  for (const value of values) {
    const stringValue = readString(value);
    if (stringValue) return stringValue;
  }
  return null;
}

function readString(value: unknown): string | null {
  return typeof value === "string" && value.trim().length > 0 ? value : null;
}

function readObject(value: unknown): Record<string, unknown> | null {
  return value && typeof value === "object" ? (value as Record<string, unknown>) : null;
}

function readRecord(value: unknown): Record<string, unknown> | undefined {
  if (!value || typeof value !== "object" || Array.isArray(value)) return undefined;
  return value as Record<string, unknown>;
}
