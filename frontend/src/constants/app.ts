export const COMPANY_NAME = "WinterSoft Technologies";
export const APP_NAME = "WinterCloud Dispatch System";

export const ROUTE_PATHS = {
  root: "/",
  login: "/login",
  register: "/register",
  challenge: "/challenge",
  appRoot: "/app",
  services: "/app/services",
  bookings: "/app/bookings",
  bookingDetail: "/app/bookings/:code",
  chatbot: "/app/chatbot",
  tickets: "/app/tickets",
  ticketDetail: "/app/tickets/:id",
  feedback: "/app/feedback",
  adminAnalytics: "/app/admin/analytics"
} as const;

export const ROUTE_BUILDERS = {
  ticketDetail: (id: string) => `/app/tickets/${id}`,
  bookingDetail: (code: string) => `/app/bookings/${code}`
};

