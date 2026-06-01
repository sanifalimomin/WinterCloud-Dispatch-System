import { useEffect, useState } from "react";
import { useParams, Link as RouterLink } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Divider,
  Paper,
  Stack,
  Typography
} from "@mui/material";
import ArrowBackIcon from "@mui/icons-material/ArrowBack";
import { apiClient } from "../../api/client";
import { ROUTE_PATHS } from "../../constants/app";
import type { Booking } from "../../services/bookings";

const STATUS_COLOR: Record<string, "warning" | "success" | "error" | "info" | "default"> = {
  PENDING: "warning",
  ACCEPTED: "info",
  SCHEDULED: "info",
  IN_PROGRESS: "info",
  COMPLETED: "success",
  REJECTED: "error",
  CANCELLED: "default"
};

export function BookingDetailPage() {
  const { code } = useParams<{ code: string }>();
  const [booking, setBooking] = useState<Booking | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!code) return;
    apiClient.get<Booking>(`/bookings/${code}`)
      .then(res => {
        setBooking(res.data);
        setError(null);
      })
      .catch(err => {
        setError(err.response?.data?.error ?? "Failed to load booking");
      })
      .finally(() => setLoading(false));
  }, [code]);

  return (
    <Container maxWidth="md">
      <Stack spacing={3}>
        <Box>
          <Button
            component={RouterLink}
            to={ROUTE_PATHS.bookings}
            startIcon={<ArrowBackIcon />}
            sx={{ mb: 1 }}
          >
            Back to bookings
          </Button>
          <Typography variant="h4">Booking {code}</Typography>
        </Box>

        {loading && (
          <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
            <CircularProgress />
          </Box>
        )}

        {error && !loading && <Alert severity="error">{error}</Alert>}

        {!loading && !error && booking && (
          <Paper variant="outlined" sx={{ borderRadius: 3, p: 3 }}>
            <Stack spacing={2}>
              <Row label="Booking code" value={booking.booking_reference_code} />
              <Divider />
              <Row label="Service" value={booking.service_access_code} />
              <Divider />
              <Row label="Date" value={booking.date} />
              <Divider />
              <Row label="Time" value={booking.time} />
              <Divider />
              <Row label="Address" value={booking.location?.address ?? "—"} />
              <Divider />
              <Row label="Client" value={booking.client_id} />
              <Divider />
              {booking.operator_id && (
                <>
                  <Row label="Operator" value={booking.operator_id} />
                  <Divider />
                </>
              )}
              {booking.worker_ids?.length > 0 && (
                <>
                  <Row label="Workers" value={booking.worker_ids.join(", ")} />
                  <Divider />
                </>
              )}
              <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                <Typography variant="body2" color="text.secondary">Status</Typography>
                <Chip
                  label={booking.status}
                  size="small"
                  color={STATUS_COLOR[booking.status] ?? "default"}
                  variant="outlined"
                />
              </Box>
              {booking.completion_time && (
                <>
                  <Divider />
                  <Row label="Completion time" value={new Date(booking.completion_time).toLocaleString()} />
                </>
              )}
              {booking.accept_or_reject_reason && (
                <>
                  <Divider />
                  <Row label="Accept / reject reason" value={booking.accept_or_reject_reason} />
                </>
              )}
              {booking.status_notes && booking.status_notes.length > 0 && (
                <>
                  <Divider />
                  <Typography variant="body2" color="text.secondary" sx={{ fontWeight: 600 }}>
                    Status notes
                  </Typography>
                  <Stack spacing={1}>
                    {booking.status_notes.map((note, i) => (
                      <Box
                        key={i}
                        sx={{ p: 1.5, bgcolor: "action.hover", borderRadius: 1, border: "1px solid", borderColor: "divider" }}
                      >
                        <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 0.5 }}>
                          {note.from_state} → {note.to_state} &nbsp;·&nbsp; {new Date(note.note_time).toLocaleString()}
                        </Typography>
                        <Typography variant="body2">{note.note_text}</Typography>
                      </Box>
                    ))}
                  </Stack>
                </>
              )}
            </Stack>
          </Paper>
        )}
      </Stack>
    </Container>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
      <Typography variant="body2" color="text.secondary">{label}</Typography>
      <Typography variant="body2">{value}</Typography>
    </Box>
  );
}
