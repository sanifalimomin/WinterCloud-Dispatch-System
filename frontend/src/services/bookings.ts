import { apiClient } from "../api/client";
import type { Booking } from "../models/wcds";

export async function fetchBookings(params?: { status?: string; date?: string }) {
  const res = await apiClient.get<{ bookings: Booking[] }>("/bookings", { params });
  return res.data.bookings;
}

export type { Booking };

