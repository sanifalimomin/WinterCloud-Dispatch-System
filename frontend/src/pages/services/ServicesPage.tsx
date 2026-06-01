import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Box,
  Chip,
  Container,
  Grid,
  Paper,
  Stack,
  Typography,
  Button,
  CircularProgress,
  Alert,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  TextField,
  IconButton
} from "@mui/material";
import AddIcon from "@mui/icons-material/Add";
import EditIcon from "@mui/icons-material/Edit";
import DeleteIcon from "@mui/icons-material/Delete";
import { fetchServices, type Service } from "../../services/services";
import { useAuth } from "../../context/AuthContext";
import { apiClient } from "../../api/client";
import { ROUTE_PATHS } from "../../constants/app";

export function ServicesPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [services, setServices] = useState<Service[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [createDialogOpen, setCreateDialogOpen] = useState(false);
  const [creating, setCreating] = useState(false);
  const [newService, setNewService] = useState({
    name: "",
    description: "",
    hourly_rate: ""
  });
  const [editDialogOpen, setEditDialogOpen] = useState(false);
  const [editService, setEditService] = useState<Service | null>(null);
  const [saving, setSaving] = useState(false);
  const [deleteDialogOpen, setDeleteDialogOpen] = useState(false);
  const [serviceToDelete, setServiceToDelete] = useState<Service | null>(null);
  const [deleting, setDeleting] = useState(false);

  const loadServices = () => {
    setLoading(true);
    fetchServices()
      .then(data => {
        setServices(data);
        setError(null);
      })
      .catch(err => {
        setError(err.message ?? "Failed to load services");
      })
      .finally(() => {
        setLoading(false);
      });
  };

  useEffect(() => {
    loadServices();
  }, []);

  const handleCreateService = async () => {
    if (!newService.name || !newService.hourly_rate) return;
    setCreating(true);
    try {
      await apiClient.post("/services", {
        name: newService.name,
        description: newService.description,
        hourly_rate: parseFloat(newService.hourly_rate)
      });
      setCreateDialogOpen(false);
      setNewService({ name: "", description: "", hourly_rate: "" });
      loadServices();
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to create service");
    } finally {
      setCreating(false);
    }
  };

  const handleEditService = async () => {
    if (!editService) return;
    setSaving(true);
    try {
      await apiClient.patch(`/services/${editService.service_access_code}`, {
        name: editService.name,
        description: editService.description,
        hourly_rate: editService.hourly_rate
      });
      setEditDialogOpen(false);
      setEditService(null);
      loadServices();
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to update service");
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteService = async () => {
    if (!serviceToDelete) return;
    setDeleting(true);
    try {
      await apiClient.delete(`/services/${serviceToDelete.service_access_code}`);
      setDeleteDialogOpen(false);
      setServiceToDelete(null);
      loadServices();
    } catch (err: any) {
      setError(err.response?.data?.error ?? "Failed to delete service");
    } finally {
      setDeleting(false);
    }
  };

  return (
    <Container maxWidth="lg">
      <Stack spacing={3}>
        <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start" }}>
          <Box>
            <Typography variant="h4" gutterBottom>
              Services catalogue
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {user?.role === "OPERATOR" 
                ? "Manage your services, set hourly rates, and track availability."
                : "Browse available services and tariffs."}
            </Typography>
          </Box>
          {user?.role === "OPERATOR" && (
            <Button
              variant="contained"
              startIcon={<AddIcon />}
              onClick={() => setCreateDialogOpen(true)}
            >
              Create Service
            </Button>
          )}
        </Box>

        {loading && (
          <Box sx={{ display: "flex", justifyContent: "center", py: 8 }}>
            <CircularProgress />
          </Box>
        )}

        {error && !loading && <Alert severity="error">{error}</Alert>}

        {!loading && !error && (
          <Grid container spacing={3}>
            {services.map(service => (
              <Grid item xs={12} md={6} key={service.service_access_code}>
                <Paper
                  variant="outlined"
                  sx={{
                    p: 3,
                    borderRadius: 3,
                    height: "100%",
                    display: "flex",
                    flexDirection: "column",
                    gap: 1
                  }}
                >
                  <Stack direction="row" spacing={1} alignItems="center" justifyContent="space-between">
                    <Typography variant="h6">{service.name}</Typography>
                    <Chip label={service.service_access_code} size="small" variant="outlined" color="secondary" />
                  </Stack>
                  <Typography variant="body2" color="text.secondary">
                    {service.description}
                  </Typography>
                  {service.owner_ids?.length > 0 && (
                    <Typography variant="caption" color="text.secondary">
                      Operator: {service.owner_ids[0]}
                    </Typography>
                  )}
                  <Typography variant="subtitle2" sx={{ mt: 1 }}>
                    {(service.hourly_rate ?? 0).toLocaleString("en-US", {
                      style: "currency",
                      currency: "USD"
                    })}{" "}
                    / hour
                  </Typography>
                  <Box sx={{ flexGrow: 1 }} />
                  <Stack direction="row" justifyContent="flex-end" spacing={1} sx={{ mt: 2 }}>
                    {user?.role === "OPERATOR" ? (
                      <>
                        <IconButton
                          size="small"
                          onClick={() => {
                            setEditService({ ...service });
                            setEditDialogOpen(true);
                          }}
                        >
                          <EditIcon />
                        </IconButton>
                        <IconButton
                          size="small"
                          color="error"
                          onClick={() => {
                            setServiceToDelete(service);
                            setDeleteDialogOpen(true);
                          }}
                        >
                          <DeleteIcon />
                        </IconButton>
                      </>
                    ) : (
                      <Button
                        size="small"
                        variant="contained"
                        onClick={() => navigate(`${ROUTE_PATHS.bookings}?service=${service.service_access_code}`)}
                      >
                        Book service
                      </Button>
                    )}
                  </Stack>
                </Paper>
              </Grid>
            ))}
            {services.length === 0 && (
              <Grid item xs={12}>
                <Paper variant="outlined" sx={{ p: 3, borderRadius: 3 }}>
                  <Typography variant="body2" color="text.secondary">
                    No services found.
                  </Typography>
                </Paper>
              </Grid>
            )}
          </Grid>
        )}
      </Stack>

      <Dialog open={createDialogOpen} onClose={() => setCreateDialogOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>Create New Service</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField
              fullWidth
              label="Service Name"
              value={newService.name}
              onChange={e => setNewService(s => ({ ...s, name: e.target.value }))}
            />
            <TextField
              fullWidth
              label="Description"
              multiline
              rows={3}
              value={newService.description}
              onChange={e => setNewService(s => ({ ...s, description: e.target.value }))}
            />
            <TextField
              fullWidth
              label="Hourly Rate ($)"
              type="number"
              value={newService.hourly_rate}
              onChange={e => setNewService(s => ({ ...s, hourly_rate: e.target.value }))}
              inputProps={{ min: 0, step: 0.01 }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCreateDialogOpen(false)} disabled={creating}>
            Cancel
          </Button>
          <Button
            variant="contained"
            onClick={handleCreateService}
            disabled={creating || !newService.name || !newService.hourly_rate}
          >
            {creating ? "Creating..." : "Create Service"}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={editDialogOpen} onClose={() => setEditDialogOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>Edit Service</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField
              fullWidth
              label="Service Name"
              value={editService?.name ?? ""}
              onChange={e => setEditService(s => s ? { ...s, name: e.target.value } : null)}
            />
            <TextField
              fullWidth
              label="Description"
              multiline
              rows={3}
              value={editService?.description ?? ""}
              onChange={e => setEditService(s => s ? { ...s, description: e.target.value } : null)}
            />
            <TextField
              fullWidth
              label="Hourly Rate ($)"
              type="number"
              value={editService?.hourly_rate ?? ""}
              onChange={e => setEditService(s => s ? { ...s, hourly_rate: parseFloat(e.target.value) || 0 } : null)}
              inputProps={{ min: 0, step: 0.01 }}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setEditDialogOpen(false)} disabled={saving}>
            Cancel
          </Button>
          <Button
            variant="contained"
            onClick={handleEditService}
            disabled={saving || !editService?.name || !editService?.hourly_rate}
          >
            {saving ? "Saving..." : "Save Changes"}
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog open={deleteDialogOpen} onClose={() => setDeleteDialogOpen(false)}>
        <DialogTitle>Delete Service</DialogTitle>
        <DialogContent>
          <Typography>
            Are you sure you want to delete "{serviceToDelete?.name}"? This action cannot be undone.
          </Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleteDialogOpen(false)} disabled={deleting}>
            Cancel
          </Button>
          <Button
            variant="contained"
            color="error"
            onClick={handleDeleteService}
            disabled={deleting}
          >
            {deleting ? "Deleting..." : "Delete"}
          </Button>
        </DialogActions>
      </Dialog>
    </Container>
  );
}

