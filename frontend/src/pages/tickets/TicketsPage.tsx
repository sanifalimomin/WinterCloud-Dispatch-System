import { useEffect, useState } from "react";
import { Link as RouterLink } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import {
  Box,
  Button,
  Chip,
  Container,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  MenuItem,
  Paper,
  Select,
  FormControl,
  InputLabel,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
  CircularProgress,
  Alert
} from "@mui/material";
import { ROUTE_BUILDERS } from "../../constants/app";
import {
  fetchIssueTickets,
  createIssueTicket,
  type IssueTicketSummary
} from "../../services/tickets";
import { fetchBookings, type Booking } from "../../services/bookings";

function sortTicketsByLastUpdatedAsc(items: IssueTicketSummary[]): IssueTicketSummary[] {
  return [...items].sort((a, b) => {
    const aTime = Date.parse(a.last_updated_at ?? "") || 0;
    const bTime = Date.parse(b.last_updated_at ?? "") || 0;
    return aTime - bTime;
  });
}

export function TicketsPage() {
  const { user } = useAuth();
  const [tickets, setTickets] = useState<IssueTicketSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [newBookingCode, setNewBookingCode] = useState("");
  const [newTitle, setNewTitle] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [bookings, setBookings] = useState<Booking[]>([]);

  const handleCreate = async () => {
    if (!newBookingCode.trim() || !newTitle.trim()) return;
    setSubmitting(true);
    setSubmitError(null);
    try {
      await createIssueTicket(newBookingCode.trim(), newTitle.trim());
      setDialogOpen(false);
      setNewBookingCode("");
      setNewTitle("");
      const userId = user?.userId ?? "";
      const data = await fetchIssueTickets(userId);
      setTickets(sortTicketsByLastUpdatedAsc(data));
    } catch (err: any) {
      setSubmitError(err.message ?? "Failed to create ticket");
    } finally {
      setSubmitting(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    const userId = user?.userId ?? "";
    setLoading(true);
    fetchIssueTickets(userId)
      .then(data => {
        if (!cancelled) {
          setTickets(sortTicketsByLastUpdatedAsc(data));
          setError(null);
        }
      })
      .catch(err => {
        if (!cancelled) {
          setError(err.message ?? "Failed to load issue tickets");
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
  }, []);

  return (
    <Container maxWidth="lg">
      <Stack spacing={3}>
        <Box display="flex" justifyContent="space-between" alignItems="center">
          <Box>
            <Typography variant="h4" gutterBottom>
              Issue tickets
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Raise and track issue tickets for your bookings.
            </Typography>
          </Box>
          {user?.role !== "OPERATOR" && <Button variant="contained" onClick={() => {
            setDialogOpen(true);
            fetchBookings().then(setBookings).catch(() => {});
          }}>New ticket</Button>}
        </Box>

        {loading && (
          <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
            <CircularProgress />
          </Box>
        )}

        {error && !loading && <Alert severity="error">{error}</Alert>}

        {!loading && !error && (
          <Paper variant="outlined" sx={{ borderRadius: 3 }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>ID</TableCell>
                  <TableCell>Booking</TableCell>
                  <TableCell>Title</TableCell>
                  <TableCell>Status</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {tickets.map(ticket => (
                  <TableRow
                    key={ticket.issue_ticket_id}
                    hover
                    component={RouterLink}
                    to={ROUTE_BUILDERS.ticketDetail(ticket.issue_ticket_id)}
                    style={{ textDecoration: "none", color: "inherit" }}
                  >
                    <TableCell>{ticket.issue_ticket_id}</TableCell>
                    <TableCell>{ticket.booking_reference_code}</TableCell>
                    <TableCell>{ticket.title}</TableCell>
                    <TableCell>
                      <Chip
                        label={ticket.status}
                        size="small"
                        color={ticket.status === "open" ? "warning" : "success"}
                        variant="outlined"
                      />
                    </TableCell>
                  </TableRow>
                ))}
                {tickets.length === 0 && (
                  <TableRow>
                    <TableCell colSpan={4}>
                      <Typography variant="body2" color="text.secondary">
                        No issue tickets found.
                      </Typography>
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </Paper>
        )}
      </Stack>

      <Dialog open={dialogOpen} onClose={() => setDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>New Issue Ticket</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            {submitError && <Alert severity="error">{submitError}</Alert>}
            <FormControl fullWidth size="small">
              <InputLabel>Booking</InputLabel>
              <Select
                label="Booking"
                value={newBookingCode}
                onChange={e => setNewBookingCode(e.target.value)}
              >
                {bookings.map(b => (
                  <MenuItem key={b.booking_reference_code} value={b.booking_reference_code}>
                    {b.booking_reference_code} — {b.service_access_code} ({b.status})
                  </MenuItem>
                ))}
              </Select>
            </FormControl>
            <TextField
              label="Title"
              value={newTitle}
              onChange={e => setNewTitle(e.target.value)}
              fullWidth
              size="small"
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDialogOpen(false)} disabled={submitting}>Cancel</Button>
          <Button
            variant="contained"
            onClick={handleCreate}
            disabled={submitting || !newBookingCode.trim() || !newTitle.trim()}
          >
            {submitting ? "Creating…" : "Create"}
          </Button>
        </DialogActions>
      </Dialog>
    </Container>
  );
}

