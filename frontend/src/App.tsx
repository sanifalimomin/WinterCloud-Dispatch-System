import { Navigate, Route, Routes } from "react-router-dom";
import { Box, CircularProgress } from "@mui/material";
import { AppShell } from "./components/layout/AppShell";
import { LandingPage } from "./pages/LandingPage";
import { LoginPage } from "./pages/auth/LoginPage";
import { RegisterPage } from "./pages/auth/RegisterPage";
import { DashboardPage } from "./pages/dashboard/DashboardPage";
import { ServicesPage } from "./pages/services/ServicesPage";
import { BookingsPage } from "./pages/bookings/BookingsPage";
import { BookingDetailPage } from "./pages/bookings/BookingDetailPage";
import { ChatbotPage } from "./pages/chatbot/ChatbotPage";
import { TicketsPage } from "./pages/tickets/TicketsPage";
import { TicketDetailPage } from "./pages/tickets/TicketDetailPage";
import { FeedbackPage } from "./pages/feedback/FeedbackPage";
import { AdminAnalyticsPage } from "./pages/admin/AdminAnalyticsPage";
import { ChallengePage } from "./pages/auth/ChallengePage";
import { ROUTE_PATHS } from "./constants/app";
import { useAuth } from "./context/AuthContext";

function ProtectedRoute({ children }: { children: JSX.Element }) {
  const { user, loading } = useAuth();
  if (loading) {
    return <Box sx={{ display: "flex", justifyContent: "center", alignItems: "center", height: "100vh" }}><CircularProgress /></Box>;
  }
  if (!user) {
    return <Navigate to={ROUTE_PATHS.login} replace />;
  }
  return children;
}

function AdminRoute({ children }: { children: JSX.Element }) {
  const { user, loading } = useAuth();
  if (loading) {
    return <Box sx={{ display: "flex", justifyContent: "center", alignItems: "center", height: "100vh" }}><CircularProgress /></Box>;
  }
  if (!user) {
    return <Navigate to={ROUTE_PATHS.login} replace />;
  }
  if (user.role !== "OPERATOR") {
    return <Navigate to={ROUTE_PATHS.appRoot} replace />;
  }
  return children;
}

export default function App() {
  const { user, loading } = useAuth();

  return (
    <Box sx={{ minHeight: "100vh", display: "flex", bgcolor: "background.default" }}>
      <AppShell>
        <Routes>
          <Route path={ROUTE_PATHS.root} element={<LandingPage />} />
          <Route path={ROUTE_PATHS.login} element={<LoginPage />} />
          <Route path={ROUTE_PATHS.register} element={<RegisterPage />} />
          <Route path={ROUTE_PATHS.challenge} element={<ChallengePage />} />
          <Route path={ROUTE_PATHS.services} element={<ServicesPage />} />
          <Route path={ROUTE_PATHS.chatbot} element={<ChatbotPage />} />
          <Route
            path="/overview"
            element={
              <ProtectedRoute>
                <Navigate to={ROUTE_PATHS.appRoot} replace />
              </ProtectedRoute>
            }
          />
          <Route
            path="/app/overview"
            element={
              <ProtectedRoute>
                <Navigate to={ROUTE_PATHS.appRoot} replace />
              </ProtectedRoute>
            }
          />
          <Route
            path="/submit-ticket"
            element={
              <ProtectedRoute>
                <Navigate to={ROUTE_PATHS.tickets} replace />
              </ProtectedRoute>
            }
          />
          <Route
            path="/app/submit-ticket"
            element={
              <ProtectedRoute>
                <Navigate to={ROUTE_PATHS.tickets} replace />
              </ProtectedRoute>
            }
          />

          <Route
            path={ROUTE_PATHS.feedback}
            element={
              <ProtectedRoute>
                <FeedbackPage />
              </ProtectedRoute>
            }
          />
          <Route
            path={ROUTE_PATHS.appRoot}
            element={
              <ProtectedRoute>
                <DashboardPage />
              </ProtectedRoute>
            }
          />
          <Route
            path={ROUTE_PATHS.bookings}
            element={
              <ProtectedRoute>
                <BookingsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path={ROUTE_PATHS.bookingDetail}
            element={
              <ProtectedRoute>
                <BookingDetailPage />
              </ProtectedRoute>
            }
          />
          <Route
            path={ROUTE_PATHS.tickets}
            element={
              <ProtectedRoute>
                <TicketsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path={ROUTE_PATHS.ticketDetail}
            element={
              <ProtectedRoute>
                <TicketDetailPage />
              </ProtectedRoute>
            }
          />

          <Route
            path={ROUTE_PATHS.adminAnalytics}
            element={
              <AdminRoute>
                <AdminAnalyticsPage />
              </AdminRoute>
            }
          />

          <Route
            path="*"
            element={
              loading ? (
                <Box sx={{ display: "flex", justifyContent: "center", alignItems: "center", height: "100vh" }}>
                  <CircularProgress />
                </Box>
              ) : (
                <Navigate
                  to={user ? ROUTE_PATHS.appRoot : ROUTE_PATHS.login}
                  replace
                />
              )
            }
          />
        </Routes>
      </AppShell>
    </Box>
  );
}

