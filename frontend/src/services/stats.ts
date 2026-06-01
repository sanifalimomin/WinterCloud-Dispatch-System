import { apiClient } from "../api/client";

export type SentimentBreakdown = {
  POSITIVE: number;
  NEGATIVE: number;
  NEUTRAL: number;
  MIXED: number;
};

export type AnalyticsUsers = {
  tracked_users?: number;
  total_logins?: number;
  active_users_last_7_days?: number;
};

export type DashboardStats = {
  total_bookings: number;
  open_bookings: number;
  total_completed: number;
  total_not_completed: number;
  avg_completion_minutes: number | null;
  total_issues: number;
  avg_rating: number | null;
  sentiment: "POSITIVE" | "NEUTRAL" | "NEGATIVE" | null;
  /** Total feedback items in Module 5 analytics store */
  feedback_count?: number;
  sentiment_breakdown?: SentimentBreakdown;
  analytics_users?: AnalyticsUsers;
  analytics_error?: string;
  analytics_status?: number;
};

export async function fetchDashboardStats(): Promise<DashboardStats> {
  const res = await apiClient.get<DashboardStats>("/stats");
  return res.data;
}
