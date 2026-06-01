import { useState, ReactNode } from "react";
import { Link as RouterLink, useLocation } from "react-router-dom";
import {
  AppBar,
  Box,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Toolbar,
  Typography,
  useMediaQuery
} from "@mui/material";
import MenuIcon from "@mui/icons-material/Menu";
import DashboardIcon from "@mui/icons-material/Dashboard";
import MiscellaneousServicesIcon from "@mui/icons-material/MiscellaneousServices";
import CalendarMonthIcon from "@mui/icons-material/CalendarMonth";
import ChatBubbleIcon from "@mui/icons-material/ChatBubble";
import ConfirmationNumberIcon from "@mui/icons-material/ConfirmationNumber";
import FeedbackIcon from "@mui/icons-material/Feedback";
import InsightsIcon from "@mui/icons-material/Insights";
import LoginIcon from "@mui/icons-material/Login";
import LogoutIcon from "@mui/icons-material/Logout";
import { Button } from "@mui/material";
import { useTheme } from "@mui/material/styles";
import { APP_NAME, ROUTE_PATHS } from "../../constants/app";
import { useAuth } from "../../context/AuthContext";

const drawerWidth = 260;

type AppShellProps = {
  children: ReactNode;
};

const baseNavItems = [
  { label: "Overview", icon: <DashboardIcon />, to: ROUTE_PATHS.appRoot, roles: ["CLIENT", "OPERATOR"] },
  { label: "Services", icon: <MiscellaneousServicesIcon />, to: ROUTE_PATHS.services, roles: ["GUEST", "CLIENT", "OPERATOR"] },
  { label: "Bookings", icon: <CalendarMonthIcon />, to: ROUTE_PATHS.bookings, roles: ["CLIENT", "OPERATOR"] },
  { label: "Chatbot", icon: <ChatBubbleIcon />, to: ROUTE_PATHS.chatbot, roles: ["GUEST", "CLIENT", "OPERATOR"] },
  { label: "Issue Tickets", icon: <ConfirmationNumberIcon />, to: ROUTE_PATHS.tickets, roles: ["CLIENT", "OPERATOR"] },
  { label: "Feedback", icon: <FeedbackIcon />, to: ROUTE_PATHS.feedback, roles: ["CLIENT", "OPERATOR"] },
  { label: "Admin Analytics", icon: <InsightsIcon />, to: ROUTE_PATHS.adminAnalytics, roles: ["OPERATOR"] }
] as const;

export function AppShell({ children }: AppShellProps) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const theme = useTheme();
  const isDesktop = useMediaQuery(theme.breakpoints.up("md"));
  const location = useLocation();
  const { user, logout } = useAuth();

  const currentRole = user?.role ?? "GUEST";
  const navItems = baseNavItems.filter(item => item.roles.includes(currentRole as any));

  const handleDrawerToggle = () => {
    setMobileOpen(prevState => !prevState);
  };

  const drawer = (
    <Box
      sx={{
        height: "100%",
        display: "flex",
        flexDirection: "column",
        bgcolor: "background.paper"
      }}
    >
      <Box sx={{ px: 3, py: 2 }}>
        <Typography variant="h6" fontWeight={700}>
          WinterCloud
        </Typography>
        <Typography variant="body2" color="text.secondary">
          Dispatch System
        </Typography>
      </Box>
      <Divider />
      <List sx={{ flex: 1 }}>
        {navItems.map(item => {
          const selected = location.pathname === item.to || location.pathname.startsWith(item.to + "/");
          return (
            <ListItemButton
              key={item.to}
              component={RouterLink}
              to={item.to}
              selected={selected}
              sx={{
                borderRadius: 3,
                mx: 1.5,
                my: 0.5
              }}
            >
              <ListItemIcon sx={{ color: "inherit", minWidth: 40 }}>{item.icon}</ListItemIcon>
              <ListItemText primary={item.label} />
            </ListItemButton>
          );
        })}
      </List>
      <Divider />
      <List sx={{ pb: 1 }}>
        {user ? (
          <ListItemButton
            sx={{ mx: 1.5, borderRadius: 999 }}
            onClick={logout}
          >
            <ListItemIcon sx={{ color: "inherit", minWidth: 40 }}>
              <LogoutIcon />
            </ListItemIcon>
            <ListItemText primary="Sign out" />
          </ListItemButton>
        ) : (
          <ListItemButton component={RouterLink} to={ROUTE_PATHS.login} sx={{ mx: 1.5, borderRadius: 999 }}>
            <ListItemIcon sx={{ color: "inherit", minWidth: 40 }}>
              <LoginIcon />
            </ListItemIcon>
            <ListItemText primary="Sign in" />
          </ListItemButton>
        )}
      </List>
    </Box>
  );

  return (
    <Box sx={{ display: "flex", width: "100%" }}>
      <AppBar
        position="fixed"
        elevation={0}
        sx={theme => ({
          zIndex: theme.zIndex.drawer + 1,
          backdropFilter: "blur(16px)",
          backgroundColor: "rgba(15,23,42,0.85)",
          borderBottom: "1px solid rgba(148,163,184,0.3)"
        })}
      >
        <Toolbar>
          {!isDesktop && (
            <IconButton
              color="inherit"
              edge="start"
              onClick={handleDrawerToggle}
              sx={{ mr: 2, display: { md: "none" } }}
            >
              <MenuIcon />
            </IconButton>
          )}
          <Typography
            variant="h6"
            noWrap
            component={RouterLink}
            to={ROUTE_PATHS.root}
            sx={{
              flexGrow: 1,
              textDecoration: "none",
              color: "inherit",
              fontWeight: 600
            }}
          >
            {APP_NAME}
          </Typography>
          {user ? (
            <>
              <Typography variant="body2" sx={{ ml: 2, opacity: 0.85 }}>
                {user.role.toLowerCase()} • {user.email ?? user.userId}
              </Typography>
              <IconButton
                color="inherit"
                sx={{ ml: 1 }}
                onClick={logout}
                aria-label="Sign out"
              >
                <LogoutIcon />
              </IconButton>
            </>
          ) : (
            <Button
              component={RouterLink}
              to={ROUTE_PATHS.login}
              color="inherit"
              startIcon={<LoginIcon />}
              sx={{ ml: 2 }}
            >
              Sign in
            </Button>
          )}
        </Toolbar>
      </AppBar>

      <Box
        component="nav"
        sx={{ width: { md: drawerWidth }, flexShrink: { md: 0 } }}
        aria-label="main navigation"
      >
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={handleDrawerToggle}
          ModalProps={{ keepMounted: true }}
          sx={{
            display: { xs: "block", md: "none" },
            "& .MuiDrawer-paper": {
              boxSizing: "border-box",
              width: drawerWidth,
              borderRight: "1px solid rgba(148,163,184,0.3)"
            }
          }}
        >
          {drawer}
        </Drawer>
        <Drawer
          variant="permanent"
          sx={{
            display: { xs: "none", md: "block" },
            "& .MuiDrawer-paper": {
              boxSizing: "border-box",
              width: drawerWidth,
              borderRight: "1px solid rgba(148,163,184,0.3)",
              mt: 8
            }
          }}
          open
        >
          {drawer}
        </Drawer>
      </Box>

      <Box
        component="main"
        sx={{
          flexGrow: 1,
          p: { xs: 2.5, md: 4 },
          mt: { xs: 7, md: 8 },
          width: { md: `calc(100% - ${drawerWidth}px)` }
        }}
      >
        {children}
      </Box>
    </Box>
  );
}

