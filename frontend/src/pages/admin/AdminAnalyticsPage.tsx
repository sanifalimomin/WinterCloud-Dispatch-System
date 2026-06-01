import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Chip,
  CircularProgress,
  Container,
  Grid,
  LinearProgress,
  Paper,
  Stack,
  Typography
} from "@mui/material";
import InsightsIcon from "@mui/icons-material/Insights";
import { fetchDashboardStats, type DashboardStats, type SentimentBreakdown } from "../../services/stats";

const SENTIMENT_COLORS: Record<keyof SentimentBreakdown, "success" | "error" | "default" | "warning"> = {
  POSITIVE: "success",
  NEGATIVE: "error",
  NEUTRAL: "default",
  MIXED: "warning"
};

export function AdminAnalyticsPage() {
  const [stats, setStats] = useState<DashboardStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchDashboardStats()
      .then((res) => {
        setStats(res);
        setError(null);
      })
      .catch((err: unknown) => {
        const message = err instanceof Error ? err.message : "Failed to load analytics";
        setError(message);
      })
      .finally(() => setLoading(false));
  }, []);

  const breakdown = stats?.sentiment_breakdown;
  const totalTagged = breakdown
    ? breakdown.POSITIVE + breakdown.NEGATIVE + breakdown.NEUTRAL + breakdown.MIXED
    : 0;

  return (
    <Container maxWidth="lg">
      <Stack spacing={3}>
        <Box>
          <Stack direction="row" spacing={1} alignItems="center">
            <InsightsIcon color="secondary" />
            <Typography variant="h4" component="h1" gutterBottom>
              Admin analytics
            </Typography>
          </Stack>
          <Typography variant="body2" color="text.secondary">
            Operator view: bookings, feedback sentiment (AWS Comprehend), and login activity from Module 5.
          </Typography>
        </Box>

        {loading && <CircularProgress size={28} />}
        {error && !loading && <Alert severity="error">{error}</Alert>}

        <Grid container spacing={3}>
          <Grid item xs={12} sm={6} md={3}>
            <KpiCard title="Open bookings" value={stats ? String(stats.open_bookings) : "—"} />
          </Grid>
          <Grid item xs={12} sm={6} md={3}>
            <KpiCard title="Completed" value={stats ? String(stats.total_completed) : "—"} />
          </Grid>
          <Grid item xs={12} sm={6} md={3}>
            <KpiCard title="Avg. rating" value={stats?.avg_rating != null ? `${stats.avg_rating}/5` : "—"} />
          </Grid>
          <Grid item xs={12} sm={6} md={3}>
            <KpiCard
              title="Overall sentiment"
              value={stats?.sentiment ? formatSentiment(stats.sentiment) : "—"}
              subtitle={
                stats?.feedback_count != null ? `${stats.feedback_count} feedback item(s)` : undefined
              }
            />
          </Grid>
        </Grid>

        <Paper variant="outlined" sx={{ p: 3, borderRadius: 3 }}>
          <Typography variant="subtitle1" gutterBottom>
            Feedback sentiment breakdown
          </Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            Counts from stored feedback (Comprehend labels: POSITIVE, NEGATIVE, NEUTRAL, MIXED).
          </Typography>
          {!stats && !loading && !error ? (
            <Typography variant="body2" color="text.secondary">
              No data yet.
            </Typography>
          ) : breakdown && totalTagged > 0 ? (
            <Stack spacing={2}>
              <Stack direction="row" flexWrap="wrap" gap={1}>
                {(Object.keys(breakdown) as (keyof SentimentBreakdown)[]).map((key) => (
                  <Chip
                    key={key}
                    label={`${key}: ${breakdown[key]}`}
                    color={SENTIMENT_COLORS[key]}
                    variant={breakdown[key] > 0 ? "filled" : "outlined"}
                    size="small"
                  />
                ))}
              </Stack>
              {(Object.keys(breakdown) as (keyof SentimentBreakdown)[]).map((key) => {
                const pct = totalTagged ? Math.round((breakdown[key] / totalTagged) * 100) : 0;
                return (
                  <Box key={key}>
                    <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 0.5 }}>
                      <Typography variant="caption" color="text.secondary">
                        {key}
                      </Typography>
                      <Typography variant="caption">{pct}%</Typography>
                    </Stack>
                    <LinearProgress
                      variant="determinate"
                      value={pct}
                      color={SENTIMENT_COLORS[key]}
                      sx={{ height: 8, borderRadius: 1 }}
                    />
                  </Box>
                );
              })}
            </Stack>
          ) : (
            <Alert severity="info">
              {stats?.analytics_error
                ? `Analytics API issue: ${stats.analytics_error}`
                : "No feedback in analytics yet. Submit feedback from the Feedback page after deploy."}
              {stats?.analytics_status != null ? ` (HTTP ${stats.analytics_status})` : ""}
            </Alert>
          )}
        </Paper>

        <Paper variant="outlined" sx={{ p: 3, borderRadius: 3 }}>
          <Typography variant="subtitle1" gutterBottom>
            Login activity (Module 5)
          </Typography>
          {stats?.analytics_users ? (
            <Grid container spacing={2} sx={{ mt: 0.5 }}>
              <Grid item xs={12} sm={4}>
                <Typography variant="caption" color="text.secondary">
                  Tracked users
                </Typography>
                <Typography variant="h6">{stats.analytics_users.tracked_users ?? "—"}</Typography>
              </Grid>
              <Grid item xs={12} sm={4}>
                <Typography variant="caption" color="text.secondary">
                  Total logins recorded
                </Typography>
                <Typography variant="h6">{stats.analytics_users.total_logins ?? "—"}</Typography>
              </Grid>
              <Grid item xs={12} sm={4}>
                <Typography variant="caption" color="text.secondary">
                  Active users (last 7 days)
                </Typography>
                <Typography variant="h6">{stats.analytics_users.active_users_last_7_days ?? "—"}</Typography>
              </Grid>
            </Grid>
          ) : (
            <Typography variant="body2" color="text.secondary">
              Login stats appear after successful sign-ins post analytics deploy.
            </Typography>
          )}
        </Paper>

        <Paper variant="outlined" sx={{ p: 3, borderRadius: 3, bgcolor: "rgba(15,23,42,0.35)" }}>
          <Typography variant="subtitle2" gutterBottom>
            Embedded BI
          </Typography>
          <Typography variant="body2" color="text.secondary">
            You can link a Looker Studio or BigQuery-backed report here when the data pipeline is connected.
          </Typography>
        </Paper>
      </Stack>
    </Container>
  );
}

function formatSentiment(s: string): string {
  return s.charAt(0) + s.slice(1).toLowerCase();
}

type KpiCardProps = {
  title: string;
  value: string;
  subtitle?: string;
};

function KpiCard({ title, value, subtitle }: KpiCardProps) {
  return (
    <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3, height: "100%" }}>
      <Typography variant="caption" color="text.secondary">
        {title}
      </Typography>
      <Typography variant="h5" sx={{ mt: 0.5 }}>
        {value}
      </Typography>
      {subtitle && (
        <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 0.5 }}>
          {subtitle}
        </Typography>
      )}
    </Paper>
  );
}
