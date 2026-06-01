import { useState } from "react";
import { Link as RouterLink, useNavigate } from "react-router-dom";
import {
  Box, Button, Container, Grid, Link, MenuItem, Paper, Select, Stack,
  TextField, Typography, Alert, FormControl, InputLabel
} from "@mui/material";
import { apiClient } from "../../api/client";
import { ROUTE_PATHS } from "../../constants/app";

export function RegisterPage() {
  const navigate = useNavigate();
  const [form, setForm] = useState({
    user_id: "", email: "", password: "", confirmPassword: "", role: "CLIENT",
    security_question: "", security_answer: "", caesar_shift: "",
  });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const set = (field: string) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
    setForm(f => ({ ...f, [field]: e.target.value }));

  const handleRegister = async () => {
    if (form.password !== form.confirmPassword) {
      setError("Passwords do not match");
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const { confirmPassword, ...submitData } = form;
      await apiClient.post("/auth/register", {
        ...submitData,
        caesar_shift: parseInt(form.caesar_shift, 10),
      });
      navigate(ROUTE_PATHS.login);
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Registration failed.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <Container maxWidth="md">
      <Box sx={{ mt: 10 }}>
        <Grid container spacing={4}>
          <Grid item xs={12} md={7}>
            <Paper elevation={8} sx={{ p: 4, borderRadius: 4, bgcolor: "background.paper", border: "1px solid rgba(148,163,184,0.4)" }}>
              <Stack spacing={3}>
                <Typography variant="h4" component="h1">Create account</Typography>
                {error && <Alert severity="error">{error}</Alert>}
                <Stack spacing={2}>
                  <TextField fullWidth label="User ID (alphanumeric)" value={form.user_id} onChange={set("user_id")} />
                  <TextField fullWidth label="Email" type="email" value={form.email} onChange={set("email")} />
                  <TextField fullWidth label="Password" type="password" value={form.password} onChange={set("password")} />
                  <TextField fullWidth label="Confirm Password" type="password" value={form.confirmPassword} onChange={set("confirmPassword")} />
                  <FormControl fullWidth>
                    <InputLabel>Role</InputLabel>
                    <Select value={form.role} label="Role" onChange={e => setForm(f => ({ ...f, role: e.target.value }))}>
                      <MenuItem value="CLIENT">Client</MenuItem>
                      <MenuItem value="OPERATOR">Operator</MenuItem>
                      <MenuItem value="WORKER">Worker</MenuItem>
                    </Select>
                  </FormControl>
                  <TextField fullWidth label="Security question" value={form.security_question} onChange={set("security_question")} />
                  <TextField fullWidth label="Security answer" value={form.security_answer} onChange={set("security_answer")} />
                  <TextField fullWidth label="Caesar shift key (1–25)" type="number" inputProps={{ min: 1, max: 25 }}
                    value={form.caesar_shift} onChange={set("caesar_shift")}
                    helperText="Remember this number — you'll use it to decrypt login challenges" />
                </Stack>
                <Button fullWidth size="large" variant="contained" onClick={handleRegister} disabled={loading}>
                  {loading ? "Creating account…" : "Create account"}
                </Button>
                <Typography variant="body2" color="text.secondary">
                  Already have an account?{" "}
                  <Link component={RouterLink} to={ROUTE_PATHS.login} underline="hover">Sign in</Link>
                </Typography>
              </Stack>
            </Paper>
          </Grid>
          <Grid item xs={12} md={5}>
            <Stack spacing={2} sx={{ mt: 2 }}>
              <Typography variant="subtitle1" color="secondary.light">Why create an account?</Typography>
              <Typography variant="body2" color="text.secondary">
                • Book residential and commercial snow services<br />
                • Track operator arrival and completion status<br />
                • Open issue tickets and chat with dispatch<br />
                • View your full feedback history
              </Typography>
            </Stack>
          </Grid>
        </Grid>
      </Box>
    </Container>
  );
}
