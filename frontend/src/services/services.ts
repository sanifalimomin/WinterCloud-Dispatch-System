import { apiClient } from "../api/client";
import type { Service } from "../models/wcds";

export async function fetchServices(params?: { status?: string }) {
  const res = await apiClient.get<{ services: Service[] }>("/services", { params });
  return res.data.services;
}

export type { Service };

