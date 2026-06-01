import { useState, type ReactElement } from "react";
import {
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Divider,
  List,
  ListItem,
  ListItemIcon,
  ListItemText,
  Paper,
  Stack,
  TextField,
  Typography
} from "@mui/material";
import AccessTimeOutlined from "@mui/icons-material/AccessTimeOutlined";
import AttachMoneyOutlined from "@mui/icons-material/AttachMoneyOutlined";
import CalendarTodayOutlined from "@mui/icons-material/CalendarTodayOutlined";
import CategoryOutlined from "@mui/icons-material/CategoryOutlined";
import ConfirmationNumberOutlined from "@mui/icons-material/ConfirmationNumberOutlined";
import EventOutlined from "@mui/icons-material/EventOutlined";
import LocalOfferOutlined from "@mui/icons-material/LocalOfferOutlined";
import NotesOutlined from "@mui/icons-material/NotesOutlined";
import PersonOutlineOutlined from "@mui/icons-material/PersonOutlineOutlined";
import ScheduleOutlined from "@mui/icons-material/ScheduleOutlined";
import TagOutlined from "@mui/icons-material/TagOutlined";
import FlagOutlined from "@mui/icons-material/FlagOutlined";
import ExploreOutlined from "@mui/icons-material/ExploreOutlined";
import MapOutlined from "@mui/icons-material/MapOutlined";
import CheckCircleOutline from "@mui/icons-material/CheckCircleOutline";
import TaskAltOutlined from "@mui/icons-material/TaskAltOutlined";
import { alpha } from "@mui/material/styles";
import { sendChatbotMessage } from "../../services/chatbot";

type ChatMessage = {
  id: string;
  from: "user" | "bot";
  text: string;
  intent?: string;
  status?: "ok" | "error";
  data?: Record<string, unknown>;
};

function firstNonEmptyString(...values: unknown[]): string | null {
  for (const value of values) {
    if (typeof value === "string" && value.trim()) return value.trim();
  }
  return null;
}

function extractDialogflowText(payload: unknown): string | null {
  if (!payload || typeof payload !== "object") return null;
  const obj = payload as Record<string, unknown>;

  const direct = firstNonEmptyString(
    obj.response,
    obj.replyText,
    obj.text,
    obj.message,
    obj.error
  );
  if (direct) return direct;

  const fulfillmentMessages =
    (obj.fulfillmentResponse as Record<string, unknown> | undefined)?.messages ??
    (obj.fulfillment_response as Record<string, unknown> | undefined)?.messages;
  if (Array.isArray(fulfillmentMessages)) {
    for (const message of fulfillmentMessages) {
      const textItems = ((message as Record<string, unknown>)?.text as Record<string, unknown> | undefined)?.text;
      if (Array.isArray(textItems)) {
        const first = firstNonEmptyString(...textItems);
        if (first) return first;
      }
    }
  }

  const responseMessages = obj.responseMessages;
  if (Array.isArray(responseMessages)) {
    for (const message of responseMessages) {
      const textItems = ((message as Record<string, unknown>)?.text as Record<string, unknown> | undefined)?.text;
      if (Array.isArray(textItems)) {
        const first = firstNonEmptyString(...textItems);
        if (first) return first;
      }
    }
  }

  return null;
}

function titleFromSnakeCase(key: string): string {
  return key
    .split("_")
    .map(part => part ? part[0].toUpperCase() + part.slice(1) : part)
    .join(" ");
}

const BOOKING_FIELD_ORDER = ["reference", "service_code", "date", "time", "status", "operator", "booked_on"] as const;

const BOOKING_FIELD_LABELS: Record<(typeof BOOKING_FIELD_ORDER)[number], string> = {
  reference: "Reference",
  service_code: "Service Code",
  date: "Date",
  time: "Time",
  status: "Status",
  operator: "Operator",
  booked_on: "Booked On"
};

function isBookingIntent(intent: string | undefined): boolean {
  return typeof intent === "string" && intent.trim().toLowerCase() === "bookinglookup";
}

function isServiceIntent(intent: string | undefined): boolean {
  return typeof intent === "string" && intent.trim().toLowerCase() === "servicelookup";
}

function isNavigationHelpIntent(intent: string | undefined): boolean {
  return typeof intent === "string" && intent.trim().toLowerCase() === "navigationhelp";
}

function isSubmitIssueIntent(intent: string | undefined): boolean {
  if (!intent || typeof intent !== "string") return false;
  const t = intent.trim().toLowerCase();
  return t === "submitconcern" || t === "submitissue";
}

const SUBMIT_ISSUE_SUCCESS_DEFAULT_FOOTER =
  "A dispatch operator will be assigned to your issue shortly and will contact you.\nYou can check the status of your issue in your account dashboard.";

function extractSubmitIssueFooter(text: string): string | null {
  const raw = text.replace(/\r\n/g, "\n").trim();
  if (!raw) return null;
  const lines = raw.split("\n");
  const startIdx = lines.findIndex(line => {
    const s = line.trim();
    return /^A dispatch\b/i.test(s) || /^You can\b/i.test(s);
  });
  if (startIdx === -1) return null;
  return lines.slice(startIdx).join("\n").trim();
}

type SubmitIssueFields = {
  ticketId: string;
  bookingRef: string;
  statusLabel: string;
  issueMessage: string;
};

function buildSubmitIssueFields(data: Record<string, unknown> | undefined): SubmitIssueFields | null {
  if (!data || typeof data !== "object") return null;
  const ticketId =
    firstNonEmptyString(
      data.issue_ticket_id,
      data.issueTicketId,
      data.ticket_id
    ) ?? "";
  if (!ticketId) return null;

  const bookingRef =
    firstNonEmptyString(
      data.reference,
      data.booking_reference,
      data.booking_reference_code,
      data.bookingReferenceCode
    ) ?? "";

  const statusLabel = firstNonEmptyString(data.status, data.state) ?? "submitted";
  const issueMessage =
    firstNonEmptyString(data.issue_message, data.issueMessage, data.message, data.title) ?? "";

  return {
    ticketId,
    bookingRef,
    statusLabel,
    issueMessage
  };
}

function parseNavigationHelpText(text: string): { lead: string; bullets: string[]; footer: string } {
  const raw = text.replace(/\r\n/g, "\n").trim();
  if (!raw) {
    return { lead: "", bullets: [], footer: "" };
  }
  const lines = raw.split("\n");
  const bullets: string[] = [];
  const before: string[] = [];
  const after: string[] = [];
  let phase: "before" | "bullets" | "after" = "before";
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed) {
      if (phase === "bullets") {
        phase = "after";
      }
      continue;
    }
    const bulletMatch = trimmed.match(/^[•\-\*]\s*(.+)$/);
    if (bulletMatch) {
      phase = "bullets";
      bullets.push(bulletMatch[1].trim());
    } else if (phase === "bullets") {
      after.push(trimmed);
    } else {
      before.push(trimmed);
    }
  }
  return {
    lead: before.join("\n\n"),
    bullets,
    footer: after.join("\n\n")
  };
}

function navigationUserTypeLabel(data: Record<string, unknown> | undefined): string | null {
  if (!data) return null;
  const raw =
    (typeof data.user_type === "string" && data.user_type) ||
    (typeof data.userType === "string" && data.userType) ||
    null;
  if (!raw?.trim()) return null;
  const t = raw.trim().toLowerCase();
  if (t === "guest") return "Guest";
  if (t === "client") return "Client";
  if (t === "operator") return "Operator";
  return raw.trim().charAt(0).toUpperCase() + raw.trim().slice(1);
}

function buildBookingFields(message: ChatMessage): Array<{ label: string; value: string; key: (typeof BOOKING_FIELD_ORDER)[number] }> {
  const data = message.data && typeof message.data === "object"
    ? Object.fromEntries(
      Object.entries(message.data)
        .map(([key, value]) => [key.toLowerCase(), value !== null && value !== undefined ? String(value).trim() : ""])
    )
    : {};

  const reference =
    data.reference ||
    data.booking_reference ||
    data.booking_reference_code ||
    "";

  return BOOKING_FIELD_ORDER.map(key => {
    const raw =
      key === "reference"
        ? reference
        : data[key] && data[key].length > 0
          ? data[key]
          : "";
    return {
      key,
      label: BOOKING_FIELD_LABELS[key],
      value: raw.length > 0 ? raw : "Not available"
    };
  });
}

const BOOKING_FIELD_ICONS: Record<(typeof BOOKING_FIELD_ORDER)[number], ReactElement> = {
  reference: <ConfirmationNumberOutlined sx={{ fontSize: 20 }} />,
  service_code: <TagOutlined sx={{ fontSize: 20 }} />,
  date: <CalendarTodayOutlined sx={{ fontSize: 20 }} />,
  time: <AccessTimeOutlined sx={{ fontSize: 20 }} />,
  status: <FlagOutlined sx={{ fontSize: 20 }} />,
  operator: <PersonOutlineOutlined sx={{ fontSize: 20 }} />,
  booked_on: <EventOutlined sx={{ fontSize: 20 }} />
};

const SERVICE_FIELD_ORDER = [
  "code",
  "name",
  "description",
  "hourly_rate",
  "availability",
  "discount_code"
] as const;

const SERVICE_FIELD_LABELS: Record<(typeof SERVICE_FIELD_ORDER)[number], string> = {
  code: "Service Code",
  name: "Name",
  description: "Description",
  hourly_rate: "Hourly Rate",
  availability: "Availability",
  discount_code: "Discount Code"
};

function formatHourlyRateDisplay(rate: string): string {
  const t = rate.trim();
  if (t === "Not available") return t;
  if (t.startsWith("$")) return t;
  return `$${t}`;
}

function buildServiceFields(message: ChatMessage): Array<{ label: string; value: string; key: string }> {
  const data = message.data && typeof message.data === "object"
    ? Object.fromEntries(
      Object.entries(message.data)
        .map(([key, value]) => [key.toLowerCase(), value !== null && value !== undefined ? String(value).trim() : ""])
    )
    : {};

  const code = data.code || data.service_code || "";

  return SERVICE_FIELD_ORDER.filter(key => {
    if (key === "code") {
      return true;
    }
    if (key === "discount_code") {
      return Boolean(data[key] && data[key].length > 0);
    }
    return true;
  }).map(key => {
    const raw =
      key === "code"
        ? code
        : data[key] && data[key].length > 0
          ? data[key]
          : "";
    return {
      key,
      label: SERVICE_FIELD_LABELS[key],
      value: raw.length > 0 ? raw : "Not available"
    };
  });
}

const SERVICE_FIELD_ICONS: Record<(typeof SERVICE_FIELD_ORDER)[number], ReactElement> = {
  code: <TagOutlined sx={{ fontSize: 20 }} />,
  name: <CategoryOutlined sx={{ fontSize: 20 }} />,
  description: <NotesOutlined sx={{ fontSize: 20 }} />,
  hourly_rate: <AttachMoneyOutlined sx={{ fontSize: 20 }} />,
  availability: <ScheduleOutlined sx={{ fontSize: 20 }} />,
  discount_code: <LocalOfferOutlined sx={{ fontSize: 20 }} />
};

export function ChatbotPage() {
  const [messages, setMessages] = useState<ChatMessage[]>([
    {
      id: "welcome",
      from: "bot",
      text:
        "Hi, I'm the WinterCloud assistant. Ask me about navigating the app, your bookings, or how to open an issue ticket."
    }
  ]);
  const [input, setInput] = useState("");
  const [sending, setSending] = useState(false);

  const handleSend = async () => {
    const trimmed = input.trim();
    if (!trimmed || sending) return;

    const userMessage: ChatMessage = {
      id: `user-${Date.now()}`,
      from: "user",
      text: trimmed
    };
    setMessages(prev => [...prev, userMessage]);
    setInput("");

    setSending(true);
    try {
      const res = await sendChatbotMessage(trimmed);
      const botText =
        extractDialogflowText(res) ??
        "The assistant replied, but the response format was unexpected.";
      const botMessage: ChatMessage = {
        id: `bot-${Date.now()}`,
        from: "bot",
        text: botText,
        intent: typeof (res as { intent?: unknown })?.intent === "string" ? (res as { intent?: string }).intent : undefined,
        status: (res as { status?: "ok" | "error" })?.status,
        data: (res as { data?: Record<string, unknown> })?.data
      };
      setMessages(prev => [...prev, botMessage]);
    } catch (err: any) {
      const errorMessage: ChatMessage = {
        id: `bot-error-${Date.now()}`,
        from: "bot",
        text: `Sorry, I couldn't reach the chatbot backend: ${err.message ?? "Unknown error"}.`
      };
      setMessages(prev => [...prev, errorMessage]);
    } finally {
      setSending(false);
    }
  };

  return (
    <Container maxWidth="md">
      <Stack spacing={3}>
        <Box>
          <Typography variant="h4" gutterBottom>
            Virtual assistant
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Ask the virtual assistant for help with bookings and services.
          </Typography>
        </Box>
        <Paper
          variant="outlined"
          sx={{
            borderRadius: 4,
            minHeight: 380,
            maxHeight: "min(70vh, 640px)",
            display: "flex",
            flexDirection: "column",
            overflow: "hidden"
          }}
        >
          <Box
            sx={{
              flex: 1,
              minHeight: 0,
              overflowY: "auto",
              p: 3,
              display: "flex",
              flexDirection: "column",
              gap: 1.5
            }}
          >
            {messages.map(message => (
              <Bubble key={message.id} from={message.from}>
                <MessageContent message={message} />
              </Bubble>
            ))}
          </Box>
          <Box
            sx={{
              borderTop: "1px solid rgba(148,163,184,0.4)",
              p: 2,
              display: "flex",
              gap: 1,
              alignItems: "center"
            }}
          >
            <TextField
              fullWidth
              size="small"
              placeholder="Type a message or ask for navigation help..."
              value={input}
              onChange={e => setInput(e.target.value)}
              onKeyDown={e => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  handleSend();
                }
              }}
            />
            <Button variant="contained" disabled={sending} onClick={handleSend}>
              {sending ? <CircularProgress size={18} /> : "Send"}
            </Button>
          </Box>
        </Paper>
      </Stack>
    </Container>
  );
}

function MessageContent({ message }: { message: ChatMessage }) {
  if (message.from === "bot") {
    if (isBookingIntent(message.intent)) {
      const hasStructuredData =
        message.data &&
        typeof message.data === "object" &&
        Object.keys(message.data).some(key => {
          const v = message.data![key];
          return v !== null && v !== undefined && String(v).trim().length > 0;
        });
      if (!hasStructuredData) {
        return (
          <Stack spacing={1.5}>
            <Chip label="Booking lookup" size="small" color="info" variant="outlined" sx={{ alignSelf: "flex-start" }} />
            <Typography variant="body2" color="text.secondary" sx={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>
              {message.text}
            </Typography>
          </Stack>
        );
      }
      const bookingFields = buildBookingFields(message);
      return (
        <Stack spacing={1.5} sx={{ width: "100%" }}>
          <Chip label="Booking lookup" size="small" color="info" variant="outlined" sx={{ alignSelf: "flex-start" }} />
          <Paper
            elevation={0}
            sx={{
              borderRadius: 2,
              overflow: "hidden",
              border: "1px solid",
              borderColor: "divider",
              bgcolor: theme => (theme.palette.mode === "dark" ? "rgba(255,255,255,0.04)" : "grey.50")
            }}
          >
            <Box
              sx={{
                px: 2,
                py: 1.25,
                borderLeft: 4,
                borderColor: "info.main",
                bgcolor: theme =>
                  theme.palette.mode === "dark" ? "rgba(2,136,209,0.15)" : alpha(theme.palette.info.main, 0.1)
              }}
            >
              <Typography variant="overline" color="info" sx={{ fontWeight: 700, letterSpacing: 0.5 }}>
                Booking details
              </Typography>
            </Box>
            <Stack divider={<Divider flexItem sx={{ opacity: 0.6 }} />} sx={{ px: 2, py: 1 }}>
              {bookingFields.map(field => (
                <Stack
                  key={field.key}
                  direction="row"
                  spacing={1.25}
                  alignItems="flex-start"
                  sx={{ py: 0.75 }}
                >
                  <Box
                    sx={{
                      color: "info.main",
                      mt: 0.25,
                      display: "flex",
                      alignItems: "center",
                      justifyContent: "center",
                      flexShrink: 0
                    }}
                  >
                    {BOOKING_FIELD_ICONS[field.key]}
                  </Box>
                  <Box sx={{ minWidth: 0, flex: 1 }}>
                    <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.25 }}>
                      {field.label}
                    </Typography>
                    {field.key === "status" && field.value !== "Not available" ? (
                      <Chip size="small" label={field.value} variant="outlined" color="info" sx={{ mt: 0.25 }} />
                    ) : (
                      <Typography
                        variant="body2"
                        sx={{
                          wordBreak: "break-word",
                          overflowWrap: "anywhere",
                          whiteSpace: "pre-wrap",
                          fontWeight: field.key === "reference" || field.key === "service_code" ? 600 : 400
                        }}
                      >
                        {field.value}
                      </Typography>
                    )}
                  </Box>
                </Stack>
              ))}
            </Stack>
          </Paper>
        </Stack>
      );
    }

    if (isServiceIntent(message.intent)) {
      const hasStructuredData =
        message.data &&
        typeof message.data === "object" &&
        Object.keys(message.data).some(key => {
          const v = message.data![key];
          return v !== null && v !== undefined && String(v).trim().length > 0;
        });
      if (!hasStructuredData) {
        return (
          <Stack spacing={1.5}>
            <Chip label="Service lookup" size="small" variant="outlined" sx={{ alignSelf: "flex-start" }} />
            <Typography variant="body2" color="text.secondary" sx={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>
              {message.text}
            </Typography>
          </Stack>
        );
      }
      const serviceFields = buildServiceFields(message);
      return (
        <Stack spacing={1.5} sx={{ width: "100%" }}>
          <Chip label="Service lookup" size="small" color="primary" variant="outlined" sx={{ alignSelf: "flex-start" }} />
          <Paper
            elevation={0}
            sx={{
              borderRadius: 2,
              overflow: "hidden",
              border: "1px solid",
              borderColor: "divider",
              bgcolor: theme => (theme.palette.mode === "dark" ? "rgba(255,255,255,0.04)" : "grey.50")
            }}
          >
            <Box
              sx={{
                px: 2,
                py: 1.25,
                borderLeft: 4,
                borderColor: "primary.main",
                bgcolor: theme =>
                  theme.palette.mode === "dark" ? "rgba(25,118,210,0.12)" : alpha(theme.palette.primary.main, 0.1)
              }}
            >
              <Typography variant="overline" color="primary" sx={{ fontWeight: 700, letterSpacing: 0.5 }}>
                Service details
              </Typography>
            </Box>
            <Stack divider={<Divider flexItem sx={{ opacity: 0.6 }} />} sx={{ px: 2, py: 1 }}>
              {serviceFields.map(field => (
                <Stack
                  key={field.key}
                  direction="row"
                  spacing={1.25}
                  alignItems="flex-start"
                  sx={{ py: 0.75 }}
                >
                  <Box
                    sx={{
                      color: "primary.main",
                      mt: 0.25,
                      display: "flex",
                      alignItems: "center",
                      justifyContent: "center",
                      flexShrink: 0
                    }}
                  >
                    {SERVICE_FIELD_ICONS[field.key as (typeof SERVICE_FIELD_ORDER)[number]]}
                  </Box>
                  <Box sx={{ minWidth: 0, flex: 1 }}>
                    <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.25 }}>
                      {field.label}
                    </Typography>
                    {field.key === "hourly_rate" && field.value !== "Not available" ? (
                      <Typography variant="body1" fontWeight={600} color="success.main">
                        {formatHourlyRateDisplay(field.value)}
                        <Typography component="span" variant="caption" color="text.secondary" sx={{ ml: 0.5 }}>
                          / hr
                        </Typography>
                      </Typography>
                    ) : field.key === "availability" && field.value !== "Not available" ? (
                      <Chip size="small" label={field.value} variant="outlined" color="secondary" sx={{ mt: 0.25 }} />
                    ) : (
                      <Typography
                        variant="body2"
                        sx={{
                          wordBreak: "break-word",
                          overflowWrap: "anywhere",
                          whiteSpace: field.key === "description" ? "pre-wrap" : "normal",
                          fontWeight: field.key === "code" || field.key === "name" ? 600 : 400
                        }}
                      >
                        {field.key === "hourly_rate" ? formatHourlyRateDisplay(field.value) : field.value}
                      </Typography>
                    )}
                  </Box>
                </Stack>
              ))}
            </Stack>
          </Paper>
        </Stack>
      );
    }

    if (isNavigationHelpIntent(message.intent)) {
      const { lead, bullets, footer } = parseNavigationHelpText(message.text);
      const data = message.data && typeof message.data === "object" ? message.data : undefined;
      const roleLabel = navigationUserTypeLabel(data);
      const sectionsRaw = data?.sections;
      const sectionLabels = Array.isArray(sectionsRaw)
        ? sectionsRaw.filter((s): s is string => typeof s === "string" && s.trim().length > 0)
        : [];

      return (
        <Stack spacing={1.5} sx={{ width: "100%" }}>
          <Stack direction="row" spacing={0.75} flexWrap="wrap" useFlexGap sx={{ alignItems: "center" }}>
            <Chip label="Navigation help" size="small" color="secondary" variant="outlined" sx={{ alignSelf: "flex-start" }} />
            {roleLabel && (
              <Chip label={roleLabel} size="small" color="secondary" variant="filled" sx={{ fontWeight: 600 }} />
            )}
            {sectionLabels.map(s => (
              <Chip key={s} label={s} size="small" variant="outlined" sx={{ textTransform: "capitalize" }} />
            ))}
          </Stack>
          <Paper
            elevation={0}
            sx={{
              borderRadius: 2,
              overflow: "hidden",
              border: "1px solid",
              borderColor: "divider",
              bgcolor: theme => (theme.palette.mode === "dark" ? "rgba(255,255,255,0.04)" : "grey.50")
            }}
          >
            <Box
              sx={{
                px: 2,
                py: 1.25,
                borderLeft: 4,
                borderColor: "secondary.main",
                bgcolor: theme =>
                  theme.palette.mode === "dark" ? "rgba(156,39,176,0.12)" : alpha(theme.palette.secondary.main, 0.08),
                display: "flex",
                alignItems: "center",
                gap: 1
              }}
            >
              <MapOutlined sx={{ color: "secondary.main", fontSize: 22 }} />
              <Typography variant="overline" color="secondary" sx={{ fontWeight: 700, letterSpacing: 0.5 }}>
                Getting around WCDS
              </Typography>
            </Box>
            <Box sx={{ px: 2, py: 1.5 }}>
              {lead ? (
                <Typography variant="body2" color="text.primary" sx={{ whiteSpace: "pre-wrap", mb: bullets.length ? 1.5 : 0 }}>
                  {lead}
                </Typography>
              ) : null}
              {bullets.length > 0 ? (
                <List dense disablePadding sx={{ py: 0 }}>
                  {bullets.map((item, i) => (
                    <ListItem key={i} alignItems="flex-start" sx={{ px: 0, py: 0.5 }}>
                      <ListItemIcon sx={{ minWidth: 36, color: "secondary.main", mt: 0.25 }}>
                        <ExploreOutlined fontSize="small" />
                      </ListItemIcon>
                      <ListItemText
                        primary={item}
                        primaryTypographyProps={{
                          variant: "body2",
                          sx: { whiteSpace: "pre-wrap", wordBreak: "break-word" }
                        }}
                      />
                    </ListItem>
                  ))}
                </List>
              ) : !lead ? (
                <Typography variant="body2" color="text.secondary" sx={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>
                  {message.text}
                </Typography>
              ) : null}
              {footer ? (
                <Typography variant="body2" color="text.secondary" sx={{ whiteSpace: "pre-wrap", mt: bullets.length || lead ? 1.5 : 0 }}>
                  {footer}
                </Typography>
              ) : null}
            </Box>
          </Paper>
        </Stack>
      );
    }

    if (message.status === "ok" && isSubmitIssueIntent(message.intent)) {
      const fields = buildSubmitIssueFields(message.data);
      if (!fields) {
        // fall through to generic rendering
      } else {
      const footer = extractSubmitIssueFooter(message.text) ?? SUBMIT_ISSUE_SUCCESS_DEFAULT_FOOTER;

      return (
        <Stack spacing={1.5} sx={{ width: "100%" }}>
          <Chip
            icon={<CheckCircleOutline sx={{ fontSize: "18px !important" }} />}
            label="Issue submitted"
            size="small"
            color="success"
            variant="filled"
            sx={{ fontWeight: 600, alignSelf: "flex-start" }}
          />

          <Typography variant="subtitle1" fontWeight={700} color="success.dark">
            Your issue has been submitted successfully!
          </Typography>

          <Paper
            elevation={0}
            sx={{
              borderRadius: 2,
              overflow: "hidden",
              border: "1px solid",
              borderColor: theme => alpha(theme.palette.success.main, 0.35),
              bgcolor: theme =>
                theme.palette.mode === "dark" ? "rgba(46,125,50,0.12)" : alpha(theme.palette.success.main, 0.06)
            }}
          >
            <Box
              sx={{
                px: 2,
                py: 1.25,
                borderLeft: 4,
                borderColor: "success.main",
                bgcolor: theme =>
                  theme.palette.mode === "dark" ? "rgba(46,125,50,0.2)" : alpha(theme.palette.success.main, 0.12),
                display: "flex",
                alignItems: "center",
                gap: 1
              }}
            >
              <TaskAltOutlined sx={{ color: "success.main", fontSize: 22 }} />
              <Typography variant="overline" color="success.dark" sx={{ fontWeight: 700, letterSpacing: 0.5 }}>
                Ticket details
              </Typography>
            </Box>
            <Stack divider={<Divider flexItem sx={{ opacity: 0.6 }} />} sx={{ px: 2, py: 1 }}>
              <Stack direction="row" spacing={1.25} alignItems="flex-start" sx={{ py: 0.75 }}>
                <Box
                  sx={{
                    color: "success.main",
                    mt: 0.25,
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    flexShrink: 0
                  }}
                >
                  <ConfirmationNumberOutlined sx={{ fontSize: 20 }} />
                </Box>
                <Box sx={{ minWidth: 0, flex: 1 }}>
                  <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.25 }}>
                    Issue ticket ID
                  </Typography>
                  <Typography
                    variant="body2"
                    component="code"
                    sx={{
                      display: "inline-block",
                      wordBreak: "break-all",
                      fontFamily: "ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace",
                      fontWeight: 600,
                      bgcolor: theme => alpha(theme.palette.success.main, 0.12),
                      px: 1,
                      py: 0.5,
                      borderRadius: 1
                    }}
                  >
                    {fields.ticketId}
                  </Typography>
                </Box>
              </Stack>

              <Stack direction="row" spacing={1.25} alignItems="flex-start" sx={{ py: 0.75 }}>
                <Box
                  sx={{
                    color: "success.main",
                    mt: 0.25,
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    flexShrink: 0
                  }}
                >
                  <TagOutlined sx={{ fontSize: 20 }} />
                </Box>
                <Box sx={{ minWidth: 0, flex: 1 }}>
                  <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.25 }}>
                    Booking reference
                  </Typography>
                  {fields.bookingRef ? (
                    <Typography variant="body2" fontWeight={600}>
                      {fields.bookingRef}
                    </Typography>
                  ) : (
                    <Typography variant="body2" color="text.secondary" fontStyle="italic">
                      Not linked to a booking
                    </Typography>
                  )}
                </Box>
              </Stack>

              <Stack direction="row" spacing={1.25} alignItems="flex-start" sx={{ py: 0.75 }}>
                <Box
                  sx={{
                    color: "success.main",
                    mt: 0.25,
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    flexShrink: 0
                  }}
                >
                  <FlagOutlined sx={{ fontSize: 20 }} />
                </Box>
                <Box sx={{ minWidth: 0, flex: 1 }}>
                  <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.25 }}>
                    Status
                  </Typography>
                  <Chip size="small" label={fields.statusLabel} color="success" variant="outlined" sx={{ fontWeight: 600 }} />
                </Box>
              </Stack>

              <Stack direction="row" spacing={1.25} alignItems="flex-start" sx={{ py: 0.75 }}>
                <Box
                  sx={{
                    color: "success.main",
                    mt: 0.25,
                    display: "flex",
                    alignItems: "center",
                    justifyContent: "center",
                    flexShrink: 0
                  }}
                >
                  <NotesOutlined sx={{ fontSize: 20 }} />
                </Box>
                <Box sx={{ minWidth: 0, flex: 1 }}>
                  <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 0.25 }}>
                    Your message
                  </Typography>
                  <Typography variant="body2" sx={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>
                    {fields.issueMessage || "—"}
                  </Typography>
                </Box>
              </Stack>
            </Stack>
          </Paper>

          <Typography variant="body2" color="text.secondary" sx={{ whiteSpace: "pre-wrap", lineHeight: 1.6 }}>
            {footer}
          </Typography>
        </Stack>
      );
      }
    }

    const entries = message.data && typeof message.data === "object"
      ? Object.entries(message.data).filter(([, value]) =>
          value !== null && value !== undefined && String(value).trim().length > 0)
      : [];

    return (
      <Stack spacing={1}>
        {message.intent && (
          <Typography variant="caption" sx={{ opacity: 0.8 }}>
            Intent: {message.intent}
          </Typography>
        )}
        <Typography variant="body2" sx={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>
          {message.text}
        </Typography>
        {entries.length > 0 && (
          <Box sx={{ mt: 0.5, p: 1.25, borderRadius: 2, bgcolor: "rgba(15,23,42,0.05)" }}>
            {entries.map(([key, value]) => (
              <Typography key={key} variant="caption" sx={{ display: "block", whiteSpace: "pre-wrap" }}>
                <strong>{titleFromSnakeCase(key)}:</strong> {String(value)}
              </Typography>
            ))}
          </Box>
        )}
      </Stack>
    );
  }

  return (
    <Typography variant="body2" sx={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>
      {message.text}
    </Typography>
  );
}

type BubbleProps = {
  from: "user" | "bot";
  children: React.ReactNode;
};

function Bubble({ from, children }: BubbleProps) {
  const align = from === "user" ? "flex-end" : "flex-start";
  const bg = from === "user" ? "primary.main" : "background.paper";
  const color = from === "user" ? "primary.contrastText" : "text.primary";

  return (
    <Box sx={{ display: "flex", justifyContent: align }}>
      <Box
        sx={{
          maxWidth: "80%",
          px: 2,
          py: 1.5,
          borderRadius: 3,
          bgcolor: bg,
          color,
          border: from === "bot" ? "1px solid rgba(148,163,184,0.4)" : "none"
        }}
      >
        {children}
      </Box>
    </Box>
  );
}

