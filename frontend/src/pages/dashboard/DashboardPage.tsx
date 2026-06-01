import { useEffect, useState } from "react";
import { Link as RouterLink } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  Container,
  Grid,
  Paper,
  Stack,
  Typography,
  CircularProgress,
  List,
  ListItem,
  ListItemText,
  Divider
} from "@mui/material";
import { useAuth } from "../../context/AuthContext";
import { apiClient } from "../../api/client";
import { ROUTE_PATHS } from "../../constants/app";
import type { DashboardStats } from "../../services/stats";

type Notification = {
  notification_id: string;
  title: string;
  body: string;
  event_type: string;
  created_at: string;
  read: boolean;
};

function formatMinutes(minutes: number): string {
  if (minutes < 60) return `${Math.round(minutes)}m`;
  const h = Math.floor(minutes / 60);
  const m = Math.round(minutes % 60);
  return m > 0 ? `${h}h ${m}m` : `${h}h`;
}

function sentimentLabel(s: DashboardStats["sentiment"], rating: number | null): string {
  if (!s) return "—";
  const stars = rating !== null ? ` (${rating}/5)` : "";
  return s.charAt(0) + s.slice(1).toLowerCase() + stars;
}

export function DashboardPage() {
  const { user } = useAuth();
  const roleLabel = user?.role === "OPERATOR" ? "Operator" : user?.role === "WORKER" ? "Worker" : "Client";

  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [notifications, setNotifications] = useState<Notification[]>([]);
  const [notifsLoading, setNotifsLoading] = useState(true);

  useEffect(() => {
    if (!user) return;

    apiClient.get<DashboardStats>("/stats")
      .then(res => setStats(res.data))
      .catch(() => {});

    apiClient.get<{ notifications: Notification[] }>("/notifications")
      .then(res => setNotifications(res.data.notifications ?? []))
      .catch(() => setNotifications([]))
      .finally(() => setNotifsLoading(false));
  }, [user]);

  const s = stats;

  return (
    <Container maxWidth="lg">
      <Stack spacing={3}>
        <Box>
          <Typography variant="h4" gutterBottom>
            {user ? `${roleLabel} dashboard` : "Operations overview"}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            High-level snapshot across services, bookings, and client feedback.
          </Typography>
        </Box>

        {user?.role === "OPERATOR" && (
          <Alert severity="info" sx={{ borderRadius: 2 }}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2} alignItems={{ sm: "center" }} justifyContent="space-between">
              <Typography variant="body2">
                Open the admin analytics dashboard for sentiment breakdown and login activity.
              </Typography>
              <Button component={RouterLink} to={ROUTE_PATHS.adminAnalytics} variant="contained" size="small" color="secondary">
                Admin analytics
              </Button>
            </Stack>
          </Alert>
        )}

        <Grid container spacing={3}>
          <Grid item xs={12} sm={6} md={4}>
            <KpiCard
              label="Open bookings"
              value={s ? String(s.open_bookings) : "—"}
              pill="active"
            />
          </Grid>
          <Grid item xs={12} sm={6} md={4}>
            <KpiCard
              label="Issue tickets"
              value={s ? String(s.total_issues) : "—"}
              pill="total"
            />
          </Grid>
          <Grid item xs={12} sm={6} md={4}>
            <KpiCard
              label="Completed"
              value={s ? String(s.total_completed) : "—"}
              pill={s ? `of ${s.total_bookings} total` : "bookings"}
            />
          </Grid>
          <Grid item xs={12} sm={6} md={4}>
            <KpiCard
              label="Not completed"
              value={s ? String(s.total_not_completed) : "—"}
              pill="rejected / cancelled"
            />
          </Grid>
          <Grid item xs={12} sm={6} md={4}>
            <KpiCard
              label="Avg. completion time"
              value={s?.avg_completion_minutes != null ? formatMinutes(s.avg_completion_minutes) : "—"}
              pill="from booking to done"
            />
          </Grid>
          <Grid item xs={12} sm={6} md={4}>
            <KpiCard
              label="Sentiment"
              value={s ? sentimentLabel(s.sentiment, s.avg_rating) : "—"}
              pill={
                s?.feedback_count != null && s.feedback_count > 0
                  ? `${s.feedback_count} in analytics`
                  : "Module 5 analytics"
              }
            />
          </Grid>
        </Grid>

        {s?.sentiment_breakdown && (
          <Paper variant="outlined" sx={{ p: 2, borderRadius: 2 }}>
            <Typography variant="caption" color="text.secondary" display="block" sx={{ mb: 1 }}>
              Sentiment breakdown (all feedback in analytics)
            </Typography>
            <Stack direction="row" flexWrap="wrap" gap={1}>
              {(["POSITIVE", "NEGATIVE", "NEUTRAL", "MIXED"] as const).map((key) => {
                const n = s.sentiment_breakdown?.[key] ?? 0;
                return (
                  <Chip
                    key={key}
                    size="small"
                    label={`${key}: ${n}`}
                    color={
                      key === "POSITIVE"
                        ? "success"
                        : key === "NEGATIVE"
                          ? "error"
                          : key === "MIXED"
                            ? "warning"
                            : "default"
                    }
                    variant={n > 0 ? "filled" : "outlined"}
                  />
                );
              })}
            </Stack>
          </Paper>
        )}

        <Grid container spacing={3}>
          <Grid item xs={12} md={7}>
            <Paper variant="outlined" sx={{ p: 3, borderRadius: 3, minHeight: 220 }}>
              <Typography variant="subtitle1" gutterBottom>
                Today&apos;s schedule
              </Typography>
              <Typography variant="body2" color="text.secondary">
                No bookings scheduled for today.
              </Typography>
            </Paper>
          </Grid>
          <Grid item xs={12} md={5}>
            <Paper variant="outlined" sx={{ p: 3, borderRadius: 3, minHeight: 220 }}>
              <Typography variant="subtitle1" gutterBottom>
                Recent notifications
              </Typography>
              {!user ? (
                <Typography variant="body2" color="text.secondary">Sign in to see notifications.</Typography>
              ) : notifsLoading ? (
                <CircularProgress size={20} />
              ) : notifications.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No notifications yet.</Typography>
              ) : (
                <List dense disablePadding>
                  {notifications.slice(0, 5).map((n, i) => (
                    <Box key={n.notification_id ?? i}>
                      <ListItem disablePadding sx={{ py: 0.5 }}>
                        <ListItemText
                          primary={n.title}
                          secondary={n.body}
                          primaryTypographyProps={{ variant: "body2", fontWeight: n.read ? 400 : 600 }}
                          secondaryTypographyProps={{ variant: "caption" }}
                        />
                      </ListItem>
                      {i < Math.min(notifications.length, 5) - 1 && <Divider />}
                    </Box>
                  ))}
                </List>
              )}
            </Paper>
          </Grid>
        </Grid>
      </Stack>
    </Container>
  );
}

type KpiCardProps = {
  label: string;
  value: string;
  pill: string;
};

function KpiCard({ label, value, pill }: KpiCardProps) {
  return (
    <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
      <Typography variant="caption" color="text.secondary">
        {label}
      </Typography>
      <Typography variant="h5" sx={{ mt: 0.5 }}>
        {value}
      </Typography>
      <Chip label={pill} size="small" color="secondary" sx={{ mt: 1 }} variant="outlined" />
    </Paper>
  );
}
