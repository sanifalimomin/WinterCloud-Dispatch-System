import { useEffect, useState } from "react";
import { useSearchParams, useNavigate } from "react-router-dom";
import {
  Box,
  Chip,
  Container,
  IconButton,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
  CircularProgress,
  Alert,
  Button,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  TextField,
  MenuItem,
  Select,
  FormControl,
  InputLabel
} from "@mui/material";
import OpenInNewIcon from "@mui/icons-material/OpenInNew";
import AddIcon from "@mui/icons-material/Add";
import CheckIcon from "@mui/icons-material/Check";
import CloseIcon from "@mui/icons-material/Close";
import DeleteIcon from "@mui/icons-material/Delete";
import { fetchBookings, type Booking } from "../../services/bookings";
import { fetchServices, type Service } from "../../services/services";
import { useAuth } from "../../context/AuthContext";
import { apiClient } from "../../api/client";
import { ROUTE_BUILDERS } from "../../constants/app";

const TERMINAL = ["COMPLETED", "REJECTED", "CANCELLED", "UNABLE_TO_COMPLETE"];

const STATUS_COLOR: Record<string, "success" | "error" | "warning" | "info" | "default"> = {
  COMPLETED: "success",
  REJECTED: "error",
  CANCELLED: "error",
  UNABLE_TO_COMPLETE: "error",
  PENDING: "warning",
  ACCEPTED: "info",
  IN_PROGRESS: "info",
};

const OPERATOR_NEXT: Record<string, string[]> = {
  ACCEPTED: ["IN_PROGRESS"],
  IN_PROGRESS: ["COMPLETED", "UNABLE_TO_COMPLETE"],
};

export function BookingsPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const isOperator = user?.role === "OPERATOR";
  const [searchParams, setSearchParams] = useSearchParams();
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [services, setServices] = useState<Service[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [createDialogOpen, setCreateDialogOpen] = useState(false);
  const [creating, setCreating] = useState(false);
  const [newBooking, setNewBooking] = useState({
    service_access_code: "",
    date: "",
    time: "",
    address: ""
  });
  const [deleteCode, setDeleteCode] = useState<string | null>(null);
  const [deleting, setDeleting] = useState(false);

  // Accept / Reject modal
  const [acceptRejectModal, setAcceptRejectModal] = useState<{ code: string; action: "accept" | "reject" } | null>(null);
  const [acceptRejectNotes, setAcceptRejectNotes] = useState("");
  const [submittingAcceptReject, setSubmittingAcceptReject] = useState(false);

  // Status update modal
  const [statusModal, setStatusModal] = useState<{ code: string; toStatus: string } | null>(null);
  const [statusModalNotes, setStatusModalNotes] = useState("");
  const [statusModalCompletionTime, setStatusModalCompletionTime] = useState("");
  const [submittingStatus, setSubmittingStatus] = useState(false);

  const loadBookings = () => {
    setLoading(true);
    fetchBookings()
      .then(data => { setBookings(data); setError(null); })
      .catch(err => setError(err.message ?? "Failed to load bookings"))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadBookings();
    fetchServices().then(setServices).catch(() => {});
  }, []);

  useEffect(() => {
    const serviceCode = searchParams.get("service");
    if (serviceCode) {
      setNewBooking(b => ({ ...b, service_access_code: serviceCode }));
      setCreateDialogOpen(true);
      setSearchParams({}, { replace: true });
    }
  }, [searchParams, setSearchParams]);

  const handleCreateBooking = async () => {
    if (!newBooking.service_access_code || !newBooking.date || !newBooking.time || !newBooking.address) return;
    setCreating(true);
    try {
      await apiClient.post("/bookings", newBooking);
      setCreateDialogOpen(false);
      setNewBooking({ service_access_code: "", date: "", time: "", address: "" });
      loadBookings();
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to create booking");
    } finally {
      setCreating(false);
    }
  };

  const handleAcceptRejectConfirm = async () => {
    if (!acceptRejectModal) return;
    setSubmittingAcceptReject(true);
    try {
      const { code, action } = acceptRejectModal;
      await apiClient.patch(`/bookings/${code}/${action}`, { notes: acceptRejectNotes });
      setAcceptRejectModal(null);
      loadBookings();
    } catch (err: any) {
      setError(err.response?.data?.error ?? `Failed to ${acceptRejectModal.action} booking`);
    } finally {
      setSubmittingAcceptReject(false);
    }
  };

  const handleStatusConfirm = async () => {
    if (!statusModal) return;
    setSubmittingStatus(true);
    try {
      const { code, toStatus } = statusModal;
      await apiClient.patch(`/bookings/${code}/status`, {
        status: toStatus,
        ...(statusModalNotes.trim() && { notes: statusModalNotes }),
        ...(statusModalCompletionTime && { completion_time: statusModalCompletionTime }),
      });
      setStatusModal(null);
      loadBookings();
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to update status");
    } finally {
      setSubmittingStatus(false);
    }
  };

  const handleDelete = async () => {
    if (!deleteCode) return;
    setDeleting(true);
    try {
      await apiClient.delete(`/bookings/${deleteCode}`);
      setDeleteCode(null);
      loadBookings();
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to cancel booking");
    } finally {
      setDeleting(false);
    }
  };

  const renderActions = (booking: Booking) => {
    if (isOperator) {
      if (booking.status === "PENDING") {
        return (
          <Box sx={{ display: "flex", gap: 0.5, justifyContent: "flex-end" }}>
            <IconButton size="small" color="success" onClick={() => {
              setAcceptRejectNotes("");
              setAcceptRejectModal({ code: booking.booking_reference_code, action: "accept" });
            }}>
              <CheckIcon fontSize="small" />
            </IconButton>
            <IconButton size="small" color="error" onClick={() => {
              setAcceptRejectNotes("");
              setAcceptRejectModal({ code: booking.booking_reference_code, action: "reject" });
            }}>
              <CloseIcon fontSize="small" />
            </IconButton>
          </Box>
        );
      }
      const nextStatuses = OPERATOR_NEXT[booking.status];
      if (nextStatuses) {
        return (
          <FormControl size="small" sx={{ minWidth: 130 }}>
            <Select
              displayEmpty
              value=""
              onChange={e => {
                setStatusModalNotes("");
                setStatusModalCompletionTime("");
                setStatusModal({ code: booking.booking_reference_code, toStatus: e.target.value });
              }}
            >
              <MenuItem value="" disabled>Update status</MenuItem>
              {nextStatuses.map(s => <MenuItem key={s} value={s}>{s}</MenuItem>)}
            </Select>
          </FormControl>
        );
      }
      return (
        <IconButton size="small" onClick={() => navigate(ROUTE_BUILDERS.bookingDetail(booking.booking_reference_code))}>
          <OpenInNewIcon fontSize="small" />
        </IconButton>
      );
    }

    return (
      <Box sx={{ display: "flex", gap: 0.5, justifyContent: "flex-end" }}>
        {booking.status === "PENDING" && (
          <IconButton size="small" color="error" onClick={() => setDeleteCode(booking.booking_reference_code)}>
            <DeleteIcon fontSize="small" />
          </IconButton>
        )}
        <IconButton size="small" onClick={() => navigate(ROUTE_BUILDERS.bookingDetail(booking.booking_reference_code))}>
          <OpenInNewIcon fontSize="small" />
        </IconButton>
      </Box>
    );
  };

  return (
    <Container maxWidth="lg">
      <Stack spacing={3}>
        <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start" }}>
          <Typography variant="h4">Your bookings</Typography>
          {!isOperator && (
            <Button variant="contained" startIcon={<AddIcon />} onClick={() => setCreateDialogOpen(true)}>
              New Booking
            </Button>
          )}
        </Box>

        {loading && <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}><CircularProgress /></Box>}
        {error && !loading && <Alert severity="error">{error}</Alert>}

        {!loading && !error && (
          <Paper variant="outlined" sx={{ borderRadius: 3 }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>Booking code</TableCell>
                  <TableCell>Service</TableCell>
                  <TableCell>Date</TableCell>
                  <TableCell>Time</TableCell>
                  <TableCell>Status</TableCell>
                  <TableCell align="right">Actions</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {bookings.map(booking => (
                  <TableRow key={booking.booking_reference_code} hover>
                    <TableCell>{booking.booking_reference_code}</TableCell>
                    <TableCell>{booking.service_access_code}</TableCell>
                    <TableCell>{booking.date}</TableCell>
                    <TableCell>{booking.time}</TableCell>
                    <TableCell>
                      <Chip
                        label={booking.status}
                        size="small"
                        color={STATUS_COLOR[booking.status] ?? "default"}
                        variant="outlined"
                      />
                    </TableCell>
                    <TableCell align="right">{renderActions(booking)}</TableCell>
                  </TableRow>
                ))}
                {bookings.length === 0 && (
                  <TableRow>
                    <TableCell colSpan={6}>
                      <Typography variant="body2" color="text.secondary">No bookings found.</Typography>
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </Paper>
        )}
      </Stack>

      <Dialog open={createDialogOpen} onClose={() => setCreateDialogOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>Create New Booking</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField
              select fullWidth label="Service"
              value={newBooking.service_access_code}
              onChange={e => setNewBooking(b => ({ ...b, service_access_code: e.target.value }))}
            >
              {services.map(service => (
                <MenuItem key={service.service_access_code} value={service.service_access_code}>
                  {service.name} - ${service.hourly_rate}/hr
                </MenuItem>
              ))}
            </TextField>
            <TextField fullWidth label="Date" type="date" value={newBooking.date}
              onChange={e => setNewBooking(b => ({ ...b, date: e.target.value }))}
              InputLabelProps={{ shrink: true }} />
            <TextField fullWidth label="Time" type="time" value={newBooking.time}
              onChange={e => setNewBooking(b => ({ ...b, time: e.target.value }))}
              InputLabelProps={{ shrink: true }} />
            <TextField fullWidth label="Address" value={newBooking.address}
              onChange={e => setNewBooking(b => ({ ...b, address: e.target.value }))}
              placeholder="Enter the service address" />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateDialogOpen(false)} disabled={creating}>Cancel</Button>
          <Button variant="contained" onClick={handleCreateBooking}
            disabled={creating || !newBooking.service_access_code || !newBooking.date || !newBooking.time || !newBooking.address}>
            {creating ? "Creating..." : "Create Booking"}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!acceptRejectModal} onClose={() => setAcceptRejectModal(null)} maxWidth="sm" fullWidth>
        <DialogTitle>
          {acceptRejectModal?.action === "accept" ? "Accept Booking" : "Reject Booking"}
        </DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <Typography variant="body2" color="text.secondary">
              {acceptRejectModal?.action === "accept"
                ? `Accept booking ${acceptRejectModal.code}?`
                : `Reject booking ${acceptRejectModal?.code}?`}
            </Typography>
            <TextField
              fullWidth
              multiline
              rows={3}
              label="Notes (optional)"
              value={acceptRejectNotes}
              onChange={e => setAcceptRejectNotes(e.target.value)}
              placeholder="Add a note for the client..."
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAcceptRejectModal(null)} disabled={submittingAcceptReject}>Cancel</Button>
          <Button
            variant="contained"
            color={acceptRejectModal?.action === "accept" ? "success" : "error"}
            onClick={handleAcceptRejectConfirm}
            disabled={submittingAcceptReject}
          >
            {submittingAcceptReject
              ? (acceptRejectModal?.action === "accept" ? "Accepting..." : "Rejecting...")
              : (acceptRejectModal?.action === "accept" ? "Accept" : "Reject")}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!statusModal} onClose={() => setStatusModal(null)} maxWidth="sm" fullWidth>
        <DialogTitle>Update Status to {statusModal?.toStatus}</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            {statusModal?.toStatus === "COMPLETED" && (
              <TextField
                fullWidth
                label="Completion time"
                type="datetime-local"
                value={statusModalCompletionTime}
                onChange={e => setStatusModalCompletionTime(e.target.value)}
                InputLabelProps={{ shrink: true }}
              />
            )}
            <TextField
              fullWidth
              multiline
              rows={3}
              label="Notes (optional)"
              value={statusModalNotes}
              onChange={e => setStatusModalNotes(e.target.value)}
              placeholder="Add a note about this status change..."
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setStatusModal(null)} disabled={submittingStatus}>Cancel</Button>
          <Button
            variant="contained"
            onClick={handleStatusConfirm}
            disabled={submittingStatus || (statusModal?.toStatus === "COMPLETED" && !statusModalCompletionTime)}
          >
            {submittingStatus ? "Updating..." : "Confirm"}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={!!deleteCode} onClose={() => setDeleteCode(null)}>
        <DialogTitle>Cancel Booking</DialogTitle>
        <DialogContent>
          <Typography>Are you sure you want to cancel booking {deleteCode}?</Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleteCode(null)} disabled={deleting}>Back</Button>
          <Button variant="contained" color="error" onClick={handleDelete} disabled={deleting}>
            {deleting ? "Cancelling..." : "Cancel Booking"}
          </Button>
        </DialogActions>
      </Dialog>
    </Container>
  );
}
