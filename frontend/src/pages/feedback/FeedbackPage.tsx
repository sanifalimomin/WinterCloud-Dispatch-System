import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  FormControl,
  Grid,
  InputLabel,
  MenuItem,
  Paper,
  Rating,
  Select,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { fetchFeedbackForService, submitFeedback, type FeedbackRecord } from "../../services/feedback";
import { fetchBookings, type Booking } from "../../services/bookings";
import { fetchServices, type Service } from "../../services/services";
import { useAuth } from "../../context/AuthContext";

type FeedbackItem = {
  service: string;
  sentiment: string;
  text: string;
  rating?: number;
};

function sentimentChipColor(s: string): "success" | "error" | "default" | "warning" {
  const u = s.toUpperCase();
  if (u === "POSITIVE") return "success";
  if (u === "NEGATIVE") return "error";
  if (u === "MIXED") return "warning";
  return "default";
}

export function FeedbackPage() {
  const { user } = useAuth();
  const isClient = user?.role === "CLIENT";

  const [bookings, setBookings] = useState<Booking[]>([]);
  const [services, setServices] = useState<Record<string, string>>({});
  const [selectedBooking, setSelectedBooking] = useState("");
  const [rating, setRating] = useState<number>(4);
  const [comment, setComment] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitSuccess, setSubmitSuccess] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const [rows, setRows] = useState<FeedbackItem[]>([]);
  const [serviceFilter, setServiceFilter] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (isClient) {
      Promise.all([
        fetchBookings({ status: "COMPLETED" }),
        fetchBookings({ status: "UNABLE_TO_COMPLETE" }),
        fetchServices(),
      ]).then(([a, b, svcs]) => {
        setBookings([...a, ...b]);
        setServices(Object.fromEntries(svcs.map((s: Service) => [s.service_access_code, s.name])));
      }).catch(() => {});
    }
  }, [isClient]);

  const loadFeedback = (filter?: string) => {
    setLoading(true);
    fetchFeedbackForService(filter || undefined)
      .then(res => {
        const data = Array.isArray(res.feedback) ? res.feedback : [];
        setRows(data.map((item: FeedbackRecord) => ({
          service: String(item.service_access_code ?? item.serviceType ?? ""),
          sentiment: String(item.sentiment ?? "Unknown"),
          text: String(item.comment ?? ""),
          rating: item.rating,
        })));
        setError(null);
      })
      .catch(err => setError(err.message ?? "Failed to load feedback"))
      .finally(() => setLoading(false));
  };

  useEffect(() => { loadFeedback(); }, []);

  useEffect(() => {
    loadFeedback(serviceFilter || undefined);
  }, [serviceFilter]);

  const handleSubmit = async () => {
    if (!selectedBooking || !rating) return;
    setSubmitting(true);
    setSubmitError(null);
    setSubmitSuccess(false);
    try {
      await submitFeedback(selectedBooking, rating, comment);
      setSubmitSuccess(true);
      setSelectedBooking("");
      setRating(4);
      setComment("");
    } catch (err: any) {
      setSubmitError(err.response?.data?.error ?? "Failed to submit feedback");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Container maxWidth="lg">
      <Stack spacing={3}>
        <Box>
          <Typography variant="h4" gutterBottom>Feedback</Typography>
          <Typography variant="body2" color="text.secondary">
            Submit and view service feedback.
          </Typography>
        </Box>

        <Grid container spacing={3}>
          {isClient && (
            <Grid item xs={12} md={5}>
              <Paper variant="outlined" sx={{ p: 3, borderRadius: 3 }}>
                <Typography variant="subtitle1" gutterBottom>Leave feedback</Typography>
                <Stack spacing={2}>
                  {submitSuccess && <Alert severity="success">Feedback submitted!</Alert>}
                  {submitError && <Alert severity="error">{submitError}</Alert>}
                  <FormControl fullWidth size="small">
                    <InputLabel>Booking</InputLabel>
                    <Select
                      label="Booking"
                      value={selectedBooking}
                      onChange={e => setSelectedBooking(e.target.value)}
                    >
                      {bookings.map(b => (
                        <MenuItem key={b.booking_reference_code} value={b.booking_reference_code}>
                          {b.booking_reference_code} — {services[b.service_access_code] ?? b.service_access_code}
                        </MenuItem>
                      ))}
                    </Select>
                  </FormControl>
                  <Box>
                    <Typography variant="body2" color="text.secondary" gutterBottom>Rating</Typography>
                    <Rating
                      value={rating}
                      onChange={(_, v) => setRating(v ?? 1)}
                      precision={1}
                    />
                  </Box>
                  <TextField
                    label="Comment"
                    multiline
                    minRows={3}
                    value={comment}
                    onChange={e => setComment(e.target.value)}
                    placeholder="Tell us how the service went..."
                  />
                  <Button
                    variant="contained"
                    onClick={handleSubmit}
                    disabled={submitting || !selectedBooking}
                  >
                    {submitting ? "Submitting…" : "Submit"}
                  </Button>
                </Stack>
              </Paper>
            </Grid>
          )}

          <Grid item xs={12} md={isClient ? 7 : 12}>
            <Paper variant="outlined" sx={{ p: 3, borderRadius: 3, minHeight: 220 }}>
              <Stack spacing={2}>
                <Typography variant="subtitle1">Recent feedback</Typography>
                <TextField
                  label="Filter by service code"
                  size="small"
                  value={serviceFilter}
                  onChange={e => setServiceFilter(e.target.value)}
                />
                {loading && <Box sx={{ display: "flex", justifyContent: "center", py: 4 }}><CircularProgress size={24} /></Box>}
                {error && !loading && <Alert severity="error">{error}</Alert>}
                {!loading && !error && (
                  <Stack spacing={1.5}>
                    {rows.map((row, i) => (
                      <Box key={i} sx={{ borderBottom: "1px solid", borderColor: "divider", pb: 1.5 }}>
                        <Stack direction="row" justifyContent="space-between" alignItems="center" flexWrap="wrap" gap={1}>
                          <Stack direction="row" alignItems="center" gap={1} flexWrap="wrap">
                            <Typography variant="caption" color="text.secondary">
                              {row.service}
                            </Typography>
                            <Chip
                              size="small"
                              label={row.sentiment}
                              color={sentimentChipColor(row.sentiment)}
                              variant="outlined"
                            />
                          </Stack>
                          {row.rating && <Rating value={row.rating} readOnly size="small" />}
                        </Stack>
                        {row.text && <Typography variant="body2" sx={{ mt: 0.5 }}>{row.text}</Typography>}
                      </Box>
                    ))}
                    {rows.length === 0 && (
                      <Typography variant="body2" color="text.secondary">No feedback found.</Typography>
                    )}
                  </Stack>
                )}
              </Stack>
            </Paper>
          </Grid>
        </Grid>
      </Stack>
    </Container>
  );
}
