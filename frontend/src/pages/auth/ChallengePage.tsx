import { useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
  Box, Button, Container, Paper, Stack, TextField, Typography, Alert
} from "@mui/material";
import { apiClient, setSessionId } from "../../api/client";
import { useAuth } from "../../context/AuthContext";
import { ROUTE_PATHS } from "../../constants/app";
import type { UserRole } from "../../context/AuthContext";

type ChallengeState = {
  userId: string;
  sessionId: string;
  encryptedPhrase: string;
  securityQuestion: string;
};

export function ChallengePage() {
  const { state } = useLocation() as { state: ChallengeState | null };
  const navigate = useNavigate();
  const { completeAuth } = useAuth();

  const [caesarAnswer, setCaesarAnswer] = useState("");
  const [securityAnswer, setSecurityAnswer] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!state) {
    navigate(ROUTE_PATHS.login, { replace: true });
    return null;
  }

  const { userId, sessionId, encryptedPhrase, securityQuestion } = state;

  const handleSubmit = async () => {
    if (!caesarAnswer.trim() || !securityAnswer.trim()) return;
    setLoading(true);
    setError(null);
    try {
      const res = await apiClient.post("/auth/security_check", {
        user_id: userId,
        session_id: sessionId,
        caesar_answer: caesarAnswer.trim().toUpperCase(),
        security_answer: securityAnswer.trim(),
      });
      const data = res.data;
      if (data.status === "ok") {
        if (data.session_id) {
          setSessionId(String(data.session_id));
        }
        completeAuth({
          userId: data.user_id,
          role: data.role as UserRole,
          email: data.email,
        });
        navigate(ROUTE_PATHS.appRoot, { replace: true });
      } else {
        setError("Verification failed. Please try again.");
      }
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Verification failed.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <Container maxWidth="sm">
      <Box sx={{ mt: 10 }}>
        <Paper elevation={8} sx={{ p: 4, borderRadius: 4, bgcolor: "background.paper", border: "1px solid rgba(148,163,184,0.4)" }}>
          <Stack spacing={3}>
            <Typography variant="h4" component="h1">Security verification</Typography>
            <Typography variant="body2" color="text.secondary">
              Complete both challenges to finish signing in.
            </Typography>
            {error && <Alert severity="error">{error}</Alert>}

            <Stack spacing={1}>
              <Typography variant="subtitle2">Caesar cipher challenge</Typography>
              <Typography variant="body2" color="text.secondary">
                Decrypt the following phrase using your personal shift key and type the original text:
              </Typography>
              <Typography variant="body1" sx={{ fontFamily: "monospace", letterSpacing: 2, color: "secondary.light" }}>
                {encryptedPhrase}
              </Typography>
              <TextField
                fullWidth
                label="Decrypted phrase"
                variant="outlined"
                value={caesarAnswer}
                onChange={e => setCaesarAnswer(e.target.value)}
                inputProps={{ style: { textTransform: "uppercase" } }}
              />
            </Stack>

            <Stack spacing={1}>
              <Typography variant="subtitle2">Security question</Typography>
              <Typography variant="body2" color="text.secondary">{securityQuestion}</Typography>
              <TextField
                fullWidth
                label="Your answer"
                variant="outlined"
                value={securityAnswer}
                onChange={e => setSecurityAnswer(e.target.value)}
                onKeyDown={e => { if (e.key === "Enter") handleSubmit(); }}
              />
            </Stack>

            <Button fullWidth size="large" variant="contained" onClick={handleSubmit} disabled={loading}>
              {loading ? "Verifying…" : "Verify & sign in"}
            </Button>
            <Button
              fullWidth
              size="large"
              variant="outlined"
              color="secondary"
              onClick={() => navigate(ROUTE_PATHS.login, { replace: true })}
              disabled={loading}
            >
              Go back to login
            </Button>
          </Stack>
        </Paper>
      </Box>
    </Container>
  );
}
