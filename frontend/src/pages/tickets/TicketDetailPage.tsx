import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import {
  Box,
  Chip,
  Container,
  Divider,
  Paper,
  Stack,
  TextField,
  Typography,
  Button,
  CircularProgress,
  Alert
} from "@mui/material";
import { fetchIssueTicket, type IssueTicketDetail } from "../../services/tickets";
import { useAuth } from "../../context/AuthContext";
import { apiClient } from "../../api/client";

export function TicketDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { user } = useAuth();
  const [ticket, setTicket] = useState<IssueTicketDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [messageText, setMessageText] = useState("");
  const [sending, setSending] = useState(false);

  useEffect(() => {
    if (!id) {
      setError("Missing ticket id");
      setLoading(false);
      return;
    }

    let cancelled = false;
    setLoading(true);
    fetchIssueTicket(id)
      .then(data => {
        if (!cancelled) {
          setTicket(data);
          setError(null);
        }
      })
      .catch(err => {
        if (!cancelled) {
          setError(err.message ?? "Failed to load issue ticket");
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [id]);

  useEffect(() => {
    if (!id) return;
    const interval = setInterval(() => {
      fetchIssueTicket(id).then(setTicket).catch(() => {});
    }, 5000);
    return () => clearInterval(interval);
  }, [id]);

  const handleSend = async () => {
    if (!messageText.trim() || !id || !user?.userId) return;
    setSending(true);
    try {
      await apiClient.post("/send-message", {
        issue_ticket_id: id,
        sender_id: user.userId,
        message_text: messageText.trim(),
      });
      setMessageText("");
      const refreshed = await fetchIssueTicket(id);
      setTicket(refreshed);
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to send message");
    } finally {
      setSending(false);
    }
  };

  if (loading) {
    return (
      <Container maxWidth="md">
        <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
          <CircularProgress />
        </Box>
      </Container>
    );
  }

  if (error || !ticket) {
    return (
      <Container maxWidth="md">
        <Alert severity="error">{error ?? "Ticket not found"}</Alert>
      </Container>
    );
  }

  return (
    <Container maxWidth="md">
      <Stack spacing={3}>
        <Box>
          <Typography variant="h4" gutterBottom>
            Ticket {ticket.issue_ticket_id}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Conversation thread for booking {ticket.booking_reference_code}.
          </Typography>
        </Box>
        <Paper
          variant="outlined"
          sx={{
            borderRadius: 4,
            overflow: "hidden",
            display: "flex",
            flexDirection: "column",
            minHeight: 360
          }}
        >
          <Box sx={{ p: 2.5, borderBottom: "1px solid rgba(148,163,184,0.4)" }}>
            <Stack direction="row" justifyContent="space-between" alignItems="center">
              <Box>
                <Typography variant="subtitle1">{ticket.title}</Typography>
                <Typography variant="caption" color="text.secondary">
                  Booking {ticket.booking_reference_code} • Client {ticket.client_id} • Operator {ticket.operator_id || "Unassigned"}
                </Typography>
              </Box>
              <Chip
                label={ticket.status}
                size="small"
                color={ticket.status === "open" ? "warning" : "success"}
                variant="outlined"
              />
            </Stack>
          </Box>

          <Box
            sx={{
              flex: 1,
              p: 2.5,
              display: "flex",
              flexDirection: "column",
              gap: 1.5
            }}
          >
            {ticket.messages.map(message => {
              const role = message.sender_id === ticket.client_id
                ? "client"
                : message.sender_id === ticket.operator_id
                ? "operator"
                : "other";
              return (
                <Message key={message.message_id} from={role} at={message.sent_at}>
                  {message.message_text}
                </Message>
              );
            })}
            {ticket.messages.length === 0 && (
              <Typography variant="body2" color="text.secondary">
                No messages yet. Once participants reply, messages will appear here.
              </Typography>
            )}
          </Box>

          <Divider />
          <Box sx={{ p: 2, display: "flex", gap: 1.5 }}>
            <TextField
              fullWidth
              size="small"
              placeholder="Type a reply to this ticket..."
              value={messageText}
              onChange={e => setMessageText(e.target.value)}
              onKeyDown={e => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); handleSend(); } }}
              disabled={sending}
            />
            <Button variant="contained" onClick={handleSend} disabled={sending || !messageText.trim()}>
              {sending ? "Sending…" : "Send"}
            </Button>
          </Box>
        </Paper>
      </Stack>
    </Container>
  );
}

type MessageProps = {
  from: "client" | "operator" | "other";
  at: string;
  children: React.ReactNode;
};

function Message({ from, at, children }: MessageProps) {
  const badgeLabel =
    from === "client" ? "Client" : from === "operator" ? "Operator" : "Other";

  return (
    <Box
      sx={{
        alignSelf: from === "client" ? "flex-start" : "flex-end",
        textAlign: from === "client" ? "left" : "right",
        maxWidth: "80%"
      }}
    >
      <Paper
        variant="outlined"
        sx={{
          p: 1.5,
          borderRadius: 3
        }}
      >
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 0.5 }}>
          <Chip label={badgeLabel} size="small" variant="outlined" />
          <Typography variant="caption" color="text.secondary">
            {at}
          </Typography>
        </Stack>
        <Typography variant="body2">{children}</Typography>
      </Paper>
    </Box>
  );
}

