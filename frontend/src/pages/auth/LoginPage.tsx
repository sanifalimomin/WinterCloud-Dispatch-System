import { useEffect, useState } from "react";
import { Link as RouterLink, useNavigate } from "react-router-dom";
import {
  Box, Button, Container, Link, Paper, Stack, TextField, Typography, Alert
} from "@mui/material";
import { apiClient } from "../../api/client";
import { ROUTE_PATHS } from "../../constants/app";
import { useAuth } from "../../context/AuthContext";

export function LoginPage() {
  const navigate = useNavigate();
  const { user, loading: authLoading } = useAuth();
  const [userId, setUserId] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!authLoading && user) {
      navigate(ROUTE_PATHS.appRoot, { replace: true });
    }
  }, [authLoading, user, navigate]);

  const handleLogin = async () => {
    if (!userId.trim() || !password) return;
    setSubmitting(true);
    setError(null);
    try {
      const res = await apiClient.post("/auth/login", { user_id: userId.trim(), password });
      const data = res.data;
      if (data.status === "challenge_required") {
        navigate(ROUTE_PATHS.challenge, {
          state: {
            userId: userId.trim(),
            sessionId: data.caesar_challenge.session_id,
            encryptedPhrase: data.caesar_challenge.encrypted_phrase,
            securityQuestion: data.security_question,
          }
        });
      } else {
        setError("Unexpected response from server.");
      }
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Login failed. Check your credentials.");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Container maxWidth="sm">
      <Box sx={{ mt: 10 }}>
        <Paper elevation={8} sx={{ p: 4, borderRadius: 4, bgcolor: "background.paper", border: "1px solid rgba(148,163,184,0.4)" }}>
          <Stack spacing={3}>
            <Typography variant="h4" component="h1">Welcome back</Typography>
            <Typography variant="body2" color="text.secondary">
              Sign in to access bookings, chat with dispatch, and manage your services.
            </Typography>
            {error && <Alert severity="error">{error}</Alert>}
            <Stack spacing={2}>
              <TextField fullWidth label="User ID or Email" variant="outlined" value={userId} onChange={e => setUserId(e.target.value)} />
              <TextField fullWidth label="Password" type="password" variant="outlined" value={password} onChange={e => setPassword(e.target.value)}
                onKeyDown={e => { if (e.key === "Enter") handleLogin(); }} />
            </Stack>
            <Button fullWidth size="large" variant="contained" onClick={handleLogin} disabled={submitting}>
              {submitting ? "Signing in…" : "Sign in"}
            </Button>
            <Stack direction="row" justifyContent="space-between">
              <Typography variant="body2" color="text.secondary">
                New here?{" "}
                <Link component={RouterLink} to={ROUTE_PATHS.register} underline="hover">Create an account</Link>
              </Typography>
              <Link component={RouterLink} to={ROUTE_PATHS.root} underline="hover" color="secondary.light">
                Continue as guest
              </Link>
            </Stack>
          </Stack>
        </Paper>
      </Box>
    </Container>
  );
}
