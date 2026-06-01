import { Link as RouterLink } from "react-router-dom";
import { Box, Button, Container, Grid, Paper, Stack, Typography } from "@mui/material";
import { APP_NAME, COMPANY_NAME, ROUTE_PATHS } from "../constants/app";
import { useAuth } from "../context/AuthContext";

export function LandingPage() {
  const { user, loading } = useAuth();

  return (
    <Box
      sx={{
        minHeight: "100vh",
        display: "flex",
        alignItems: "center",
        bgcolor: "radial-gradient(circle at top, #1d4ed8 0, #020617 45%)"
      }}
    >
      <Container maxWidth="lg">
        <Grid container spacing={6} alignItems="center">
          <Grid item xs={12} md={6}>
            <Stack spacing={3}>
              <Typography variant="overline" color="secondary.light" letterSpacing={2}>
                {COMPANY_NAME}
              </Typography>
              <Typography variant="h2" component="h1">
                {APP_NAME}
              </Typography>
              <Typography variant="body1" color="text.secondary">
                Track services, manage bookings, talk to the virtual assistant, and stay in sync with your
                dispatch team – all in a single, cloud-native console.
              </Typography>
              {loading ? (
                <Typography variant="body2" color="text.secondary">
                  Checking session...
                </Typography>
              ) : !user ? (
                <>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <Button
                      component={RouterLink}
                      to={ROUTE_PATHS.login}
                      variant="contained"
                      size="large"
                      sx={{ px: 4 }}
                    >
                      Sign in
                    </Button>
                    <Button
                      component={RouterLink}
                      to={ROUTE_PATHS.register}
                      variant="outlined"
                      color="secondary"
                      size="large"
                      sx={{ px: 4 }}
                    >
                      Create client account
                    </Button>
                  </Stack>
                  <Typography variant="caption" color="text.secondary">
                    Guests can browse services and talk to the assistant without an account.
                  </Typography>
                </>
              ) : (
                <Stack spacing={1.5}>
                  <Typography variant="body2" color="secondary.light">
                    You&apos;re signed in as {user.role.toLowerCase()}. Use the left navigation to explore your
                    dashboard, bookings, and tickets.
                  </Typography>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2} alignItems="flex-start">
                    <Button component={RouterLink} to={ROUTE_PATHS.appRoot} variant="contained" size="large" sx={{ px: 4 }}>
                      Open dashboard
                    </Button>
                    {user.role === "OPERATOR" && (
                      <Button
                        component={RouterLink}
                        to={ROUTE_PATHS.adminAnalytics}
                        variant="outlined"
                        color="secondary"
                        size="large"
                        sx={{ px: 4 }}
                      >
                        Admin analytics
                      </Button>
                    )}
                  </Stack>
                </Stack>
              )}
            </Stack>
          </Grid>
          <Grid item xs={12} md={6}>
            <Paper
              elevation={10}
              sx={{
                p: 3,
                bgcolor: "rgba(15,23,42,0.9)",
                borderRadius: 4,
                border: "1px solid rgba(148,163,184,0.5)",
                backdropFilter: "blur(16px)"
              }}
            >
              <Typography variant="subtitle2" color="secondary.light" gutterBottom>
                Live operations snapshot
              </Typography>
              <Grid container spacing={2}>
                <Grid item xs={6}>
                  <MetricCard label="Active bookings" value="24" trend="+6 today" />
                </Grid>
                <Grid item xs={6}>
                  <MetricCard label="On-route operators" value="9" trend="3 arriving soon" />
                </Grid>
                <Grid item xs={6}>
                  <MetricCard label="Avg. response time" value="4m" trend="under target" />
                </Grid>
                <Grid item xs={6}>
                  <MetricCard label="Feedback score" value="4.7★" trend="last 30 days" />
                </Grid>
              </Grid>
            </Paper>
          </Grid>
        </Grid>
      </Container>
    </Box>
  );
}

type MetricCardProps = {
  label: string;
  value: string;
  trend: string;
};

function MetricCard({ label, value, trend }: MetricCardProps) {
  return (
    <Paper
      variant="outlined"
      sx={{
        p: 2,
        borderRadius: 3,
        borderColor: "rgba(148,163,184,0.4)",
        bgcolor: "rgba(15,23,42,0.9)"
      }}
    >
      <Typography variant="caption" color="text.secondary">
        {label}
      </Typography>
      <Typography variant="h5" sx={{ mt: 0.5 }}>
        {value}
      </Typography>
      <Typography variant="caption" color="secondary.light">
        {trend}
      </Typography>
    </Paper>
  );
}

